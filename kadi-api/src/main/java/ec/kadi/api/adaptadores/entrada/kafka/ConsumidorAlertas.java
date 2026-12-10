package ec.kadi.api.adaptadores.entrada.kafka;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.puertos.entrada.RecibirAlertas;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Consume {@code alertas-riesgo}, el tópico que publica Spark Structured Streaming. */
@Component
public class ConsumidorAlertas {

    private static final Logger LOG = Logger.getLogger(ConsumidorAlertas.class.getName());
    private static final Duration ESPERA_MAXIMA = Duration.ofSeconds(10);

    private final RecibirAlertas alertas;
    private final JsonMapper json;

    public ConsumidorAlertas(RecibirAlertas alertas, JsonMapper json) {
        this.alertas = alertas;
        this.json = json;
    }

    @KafkaListener(topics = "${kadi.topico-alertas}", groupId = "${spring.application.name}")
    public void recibir(String mensaje) {
        Alerta alerta;
        try {
            alerta = json.readValue(mensaje, Alerta.class);
        } catch (JacksonException e) {
            // un mensaje mal formado no debe detener el consumo
            LOG.log(Level.WARNING, "Mensaje inválido en alertas-riesgo: " + mensaje, e);
            return;
        }
        // el hilo del listener es de Kafka, no del event loop: aquí se puede esperar
        alertas.recibir(alerta).block(ESPERA_MAXIMA);
    }
}
