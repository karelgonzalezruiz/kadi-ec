package ec.kadi.api.adaptadores.entrada.kafka;

import ec.kadi.api.dominio.ErrorIngesta;
import ec.kadi.api.dominio.puertos.entrada.VigilarIngesta;
import java.time.Duration;
import java.util.logging.Logger;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consume la dead letter queue {@code ingesta-errores} y la deja consultable en la API. */
@Component
public class ConsumidorErrores {

    private static final Logger LOG = Logger.getLogger(ConsumidorErrores.class.getName());

    private final VigilarIngesta ingesta;
    private final JsonMapper json;

    public ConsumidorErrores(VigilarIngesta ingesta, JsonMapper json) {
        this.ingesta = ingesta;
        this.json = json;
    }

    @KafkaListener(topics = "ingesta-errores", groupId = "${spring.application.name}")
    public void recibir(String mensaje) {
        ErrorIngesta error;
        try {
            JsonNode n = json.readTree(mensaje);
            error = new ErrorIngesta(texto(n, "topico"), texto(n, "mensaje"), texto(n, "motivo"),
                    texto(n, "origen"), texto(n, "detectado"), null);
        } catch (JacksonException e) {
            error = new ErrorIngesta(null, mensaje, "registro de error ilegible", null, null, null);
        }
        if (error.motivo() == null) {
            LOG.warning("Registro sin motivo en ingesta-errores");
            return;
        }
        ingesta.registrar(error).block(Duration.ofSeconds(10));
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        return v == null || v.isNull() ? null : v.asText();
    }
}
