package ec.kadi.api.dominio;

/** Mensaje que un usuario escribió al bot. */
public record MensajeEntrante(String chat, String texto) {
}
