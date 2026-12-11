package ec.kadi.api.adaptadores.salida.telegram;

import ec.kadi.api.dominio.ChatNoDisponible;
import ec.kadi.api.dominio.MensajeEntrante;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import tools.jackson.databind.JsonNode;

/**
 * Adaptador de la Bot API de Telegram. Recibe con long polling ({@code getUpdates}), así la API
 * no necesita una URL pública. Sin token queda inactivo. Los errores nunca se registran con la
 * URL, porque esta lleva el token.
 */
public final class MensajeriaTelegram implements Mensajeria {

    private static final int ESPERA_SEGUNDOS = 25;

    private final WebClient cliente;
    private final boolean activa;
    private final AtomicLong siguiente = new AtomicLong();

    public MensajeriaTelegram(WebClient.Builder builder, String token) {
        this.activa = token != null && !token.isBlank();
        this.cliente = builder.baseUrl("https://api.telegram.org/bot" + (activa ? token.strip() : "-")).build();
    }

    @Override
    public boolean activa() {
        return activa;
    }

    @Override
    public Mono<Void> enviar(String chat, String texto) {
        return cliente.post().uri("/sendMessage")
                .bodyValue(Map.of("chat_id", chat, "text", texto, "disable_web_page_preview", true))
                .retrieve()
                .onStatus(estado -> estado.value() == 403, r -> r.releaseBody().then(Mono.error(new ChatNoDisponible())))
                .bodyToMono(JsonNode.class)
                .timeout(Duration.ofSeconds(20))
                .then();
    }

    @Override
    public Mono<Void> presentar(Map<String, String> comandos, String descripcion, String corta) {
        List<Map<String, String>> lista = comandos.entrySet().stream()
                .map(c -> Map.of("command", c.getKey(), "description", c.getValue())).toList();
        return llamar("/setMyCommands", Map.of("commands", lista))
                .then(llamar("/setMyDescription", Map.of("description", descripcion)))
                .then(llamar("/setMyShortDescription", Map.of("short_description", corta)));
    }

    private Mono<Void> llamar(String metodo, Map<String, ?> cuerpo) {
        return cliente.post().uri(metodo).bodyValue(cuerpo).retrieve().bodyToMono(JsonNode.class)
                .timeout(Duration.ofSeconds(20)).then();
    }

    @Override
    public Flux<MensajeEntrante> recibir() {
        return Mono.defer(() -> cliente.get()
                        .uri(u -> u.path("/getUpdates")
                                .queryParam("timeout", ESPERA_SEGUNDOS)
                                .queryParam("offset", siguiente.get())
                                .queryParam("allowed_updates", "[\"message\"]")
                                .build())
                        .retrieve()
                        .bodyToMono(JsonNode.class)
                        .timeout(Duration.ofSeconds(ESPERA_SEGUNDOS + 15)))
                .retryWhen(Retry.backoff(Long.MAX_VALUE, Duration.ofSeconds(2)).maxBackoff(Duration.ofMinutes(1)))
                .repeat()
                .flatMapIterable(this::mensajes);
    }

    private List<MensajeEntrante> mensajes(JsonNode respuesta) {
        List<MensajeEntrante> lista = new ArrayList<>();
        for (JsonNode u : respuesta.path("result")) {
            siguiente.set(u.path("update_id").asLong() + 1);
            JsonNode m = u.path("message");
            if (m.hasNonNull("text")) {
                lista.add(new MensajeEntrante(m.path("chat").path("id").asText(), m.path("text").asText()));
            }
        }
        return lista;
    }
}
