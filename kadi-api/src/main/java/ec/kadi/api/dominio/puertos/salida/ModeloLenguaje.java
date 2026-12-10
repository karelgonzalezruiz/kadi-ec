package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.chat.Herramienta;
import ec.kadi.api.dominio.chat.MensajeChat;
import java.util.List;
import reactor.core.publisher.Mono;

/** Modelo de lenguaje local que redacta textos (puerto de salida). */
public interface ModeloLenguaje {

    /** Nombre del modelo, para informar quién redactó. */
    String nombre();

    /** Respuesta del modelo a un mensaje de sistema y uno de usuario, con temperatura 0. */
    Mono<String> completar(String sistema, String usuario);

    /**
     * Un turno de conversación con herramientas: devuelve el mensaje del asistente, que trae
     * texto o pedidos de herramientas.
     */
    default Mono<MensajeChat> conversar(List<MensajeChat> mensajes, List<Herramienta> herramientas) {
        return Mono.error(new UnsupportedOperationException("Este modelo no conversa con herramientas"));
    }
}
