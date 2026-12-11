package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.MensajeEntrante;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Canal de mensajería con los equipos de salud (puerto de salida). */
public interface Mensajeria {

    /** Falso si el canal no está configurado (sin token): el bot no arranca. */
    boolean activa();

    /** Falla con {@link ec.kadi.api.dominio.ChatNoDisponible} si la persona bloqueó el bot. */
    Mono<Void> enviar(String chat, String texto);

    /** Menú de comandos (nombre sin barra y descripción) y textos del perfil del bot. */
    default Mono<Void> presentar(java.util.Map<String, String> comandos, String descripcion, String corta) {
        return Mono.empty();
    }

    /** Mensajes que llegan al bot; no termina. */
    Flux<MensajeEntrante> recibir();
}
