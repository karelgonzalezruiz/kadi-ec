package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import java.util.List;
import reactor.core.publisher.Mono;

/** Chat analista: preguntas en lenguaje natural sobre los datos de KADI (puerto de entrada). */
public interface ConversarAnalista {

    /** Responde el último mensaje del usuario; {@code historial} va del más viejo al más nuevo. */
    Mono<RespuestaAnalista> responder(List<MensajeChat> historial);
}
