package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.Alerta;
import java.time.Instant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Historial persistente de alertas recibidas (puerto de salida). */
public interface HistorialAlertas {

    Mono<Alerta> guardar(Alerta alerta);

    Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite);

    Mono<Long> total();

    /** Momento de la última alerta recibida; vacío si no hay ninguna. */
    Mono<Instant> ultima();
}
