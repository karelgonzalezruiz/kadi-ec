package ec.kadi.api.adaptadores.salida.kafka;

import ec.kadi.api.dominio.puertos.salida.ColaErrores;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.kafka.core.KafkaTemplate;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/** Publica en el tópico {@code ingesta-errores} con el mismo formato que kadi-streaming. */
public final class ColaErroresKafka implements ColaErrores {

    static final String TOPICO = "ingesta-errores";

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final Clock reloj;

    public ColaErroresKafka(KafkaTemplate<String, String> kafka, JsonMapper json, Clock reloj) {
        this.kafka = kafka;
        this.json = json;
        this.reloj = reloj;
    }

    @Override
    public Mono<Void> rechazar(String topico, String mensaje, String motivo) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("topico", topico);
        error.put("mensaje", mensaje);
        error.put("motivo", motivo);
        error.put("origen", "kadi-api");
        error.put("detectado", reloj.instant().toString());
        return Mono.fromFuture(() -> kafka.send(TOPICO, topico, json.writeValueAsString(error))).then();
    }
}
