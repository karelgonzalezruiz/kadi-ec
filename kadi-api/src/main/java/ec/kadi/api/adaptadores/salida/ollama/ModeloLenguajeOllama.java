package ec.kadi.api.adaptadores.salida.ollama;

import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Adaptador de Ollama (API {@code /api/chat}): temperatura 0 para que el mismo dato dé el
 * mismo texto, y sin modo de razonamiento para responder rápido.
 */
public final class ModeloLenguajeOllama implements ModeloLenguaje {

    private final WebClient cliente;
    private final String modelo;
    private final Duration espera;

    public ModeloLenguajeOllama(WebClient.Builder builder, String url, String modelo, Duration espera) {
        this.cliente = builder.baseUrl(url).build();
        this.modelo = modelo;
        this.espera = espera;
    }

    @Override
    public String nombre() {
        return modelo;
    }

    @Override
    public Mono<String> completar(String sistema, String usuario) {
        Map<String, Object> cuerpo = Map.of(
                "model", modelo,
                "stream", false,
                "think", false,
                "keep_alive", "30m",
                "options", Map.of("temperature", 0, "num_predict", 400, "num_ctx", 4096),
                "messages", List.of(
                        Map.of("role", "system", "content", sistema),
                        Map.of("role", "user", "content", usuario)));
        return cliente.post().uri("/api/chat")
                .bodyValue(cuerpo)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(r -> r.path("message").path("content").asText(""))
                .timeout(espera);
    }
}
