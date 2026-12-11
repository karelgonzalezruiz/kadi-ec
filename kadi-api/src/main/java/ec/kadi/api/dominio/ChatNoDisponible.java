package ec.kadi.api.dominio;

/** El destinatario bloqueó el bot o eliminó el chat: no tiene sentido volver a escribirle. */
public final class ChatNoDisponible extends RuntimeException {

    public ChatNoDisponible() {
        super("El chat ya no recibe mensajes del bot");
    }
}
