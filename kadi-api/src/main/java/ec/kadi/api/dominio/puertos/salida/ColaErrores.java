package ec.kadi.api.dominio.puertos.salida;

import reactor.core.publisher.Mono;

/** Publica mensajes rechazados en la dead letter queue (puerto de salida). */
public interface ColaErrores {

    Mono<Void> rechazar(String topico, String mensaje, String motivo);
}
