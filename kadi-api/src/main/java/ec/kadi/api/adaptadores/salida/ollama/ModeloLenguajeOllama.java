package ec.kadi.api.adaptadores.salida.ollama;

import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.time.Duration;
import ec.kadi.api.dominio.chat.Herramienta;
import ec.kadi.api.dominio.chat.LlamadaHerramienta;
import ec.kadi.api.dominio.chat.MensajeChat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de Ollama (API {@code /api/chat}): temperatura 0 para que el mismo dato dé el
 * mismo texto, y sin modo de razonamiento para responder rápido.
 */
public final class ModeloLenguajeOllama implements ModeloLenguaje {

    private final WebClient cliente;
    private final String modelo;
    private final Duration espera;
    private final JsonMapper json;

    public ModeloLenguajeOllama(WebClient.Builder builder, String url, String modelo, Duration espera, JsonMapper json) {
        this.cliente = builder.baseUrl(url).build();
        this.modelo = modelo;
        this.espera = espera;
        this.json = json;
    }

    @Override
    public Mono<MensajeChat> conversar(List<MensajeChat> mensajes, List<Herramienta> herramientas) {
        List<Map<String, Object>> enviados = new ArrayList<>();
        for (MensajeChat m : mensajes) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("role", m.rol());
            e.put("content", m.contenido() == null ? "" : m.contenido());
            if (!m.llamadas().isEmpty()) {
                e.put("tool_calls", m.llamadas().stream()
                        .map(l -> Map.of("function", Map.of("name", l.nombre(), "arguments", l.argumentos())))
                        .toList());
            }
            if (m.herramienta() != null) {
                e.put("tool_name", m.herramienta());
            }
            enviados.add(e);
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("model", modelo);
        cuerpo.put("stream", false);
        cuerpo.put("think", false);
        cuerpo.put("keep_alive", "30m");
        // el chat lleva el historial y los resultados de las herramientas: más contexto que una explicación
        cuerpo.put("options", Map.of("temperature", 0, "num_predict", 600, "num_ctx", 8192));
        cuerpo.put("messages", enviados);
        cuerpo.put("tools", herramientas.stream()
                .map(h -> Map.of("type", "function", "function",
                        Map.of("name", h.nombre(), "description", h.descripcion(), "parameters", h.parametros())))
                .toList());
        return cliente.post().uri("/api/chat")
                .bodyValue(cuerpo)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(espera)
                .map(r -> mensaje(r.path("message")));
    }

    @SuppressWarnings("unchecked")
    private MensajeChat mensaje(JsonNode m) {
        List<LlamadaHerramienta> llamadas = new ArrayList<>();
        for (JsonNode c : m.path("tool_calls")) {
            JsonNode f = c.path("function");
            JsonNode argumentos = f.path("arguments");
            Map<String, Object> args = argumentos.isObject() ? json.treeToValue(argumentos, Map.class)
                    : argumentos.isString() ? json.readValue(argumentos.asText(), Map.class) : Map.of();
            llamadas.add(new LlamadaHerramienta(f.path("name").asText(), args));
        }
        return new MensajeChat("assistant", m.path("content").asText(""), llamadas, null);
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
