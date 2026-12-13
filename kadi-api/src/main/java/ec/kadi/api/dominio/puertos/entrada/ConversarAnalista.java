package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.chat.ContextoChat;
import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import java.util.List;
import reactor.core.publisher.Mono;

/** Chat analista: preguntas en lenguaje natural sobre los datos de KADI (puerto de entrada). */
public interface ConversarAnalista {

    /**
     * Responde el último mensaje del usuario; {@code historial} va del más viejo al más nuevo y
     * {@code contexto} dice qué enfermedad y provincia está mirando en el dashboard.
     */
    Mono<RespuestaAnalista> responder(List<MensajeChat> historial, ContextoChat contexto);

    default Mono<RespuestaAnalista> responder(List<MensajeChat> historial) {
        return responder(historial, ContextoChat.NINGUNO);
    }
}
