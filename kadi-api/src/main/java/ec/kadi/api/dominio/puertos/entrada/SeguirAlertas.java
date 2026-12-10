package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.Alerta;
import reactor.core.publisher.Flux;

/** Lectura de alertas: el historial y el flujo en vivo (puerto de entrada). */
public interface SeguirAlertas {

    /** Últimas alertas registradas, de la más nueva a la más vieja; filtros opcionales. */
    Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite);

    /** Alertas a medida que llegan; no termina mientras el cliente siga conectado. */
    Flux<Alerta> enVivo();
}
