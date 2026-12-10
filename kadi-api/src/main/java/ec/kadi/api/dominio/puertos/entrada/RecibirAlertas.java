package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.Alerta;
import reactor.core.publisher.Mono;

/** Entrada de alertas nuevas desde la capa de velocidad (puerto de entrada). */
public interface RecibirAlertas {

    /**
     * Valida, guarda en el historial y difunde a los clientes conectados. Una alerta inválida
     * se descarta y el resultado queda vacío.
     */
    Mono<Alerta> recibir(Alerta alerta);
}
