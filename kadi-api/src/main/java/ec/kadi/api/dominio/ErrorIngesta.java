package ec.kadi.api.dominio;

import java.time.Instant;

/**
 * Mensaje rechazado en la ingesta (dead letter queue {@code ingesta-errores}).
 *
 * @param topico tópico donde llegó el mensaje original
 * @param mensaje el mensaje original, tal cual
 * @param origen componente que lo rechazó (kadi-streaming, kadi-replay, kadi-api)
 * @param detectado cuándo lo rechazó ese componente
 * @param recibido cuándo lo registró la API
 */
public record ErrorIngesta(String topico, String mensaje, String motivo, String origen, String detectado,
                           Instant recibido) {

    public ErrorIngesta recibidoEn(Instant instante) {
        return new ErrorIngesta(topico, mensaje, motivo, origen, detectado, instante);
    }
}
