package ec.kadi.api.dominio.chat;

import java.util.List;

/**
 * Mensaje de una conversación con el modelo de lenguaje.
 *
 * @param rol system, user, assistant o tool
 * @param llamadas herramientas que pide el asistente (vacío si responde con texto)
 * @param herramienta nombre de la herramienta cuyo resultado lleva este mensaje (rol tool)
 */
public record MensajeChat(String rol, String contenido, List<LlamadaHerramienta> llamadas, String herramienta) {

    public MensajeChat {
        llamadas = llamadas == null ? List.of() : List.copyOf(llamadas);
    }

    public static MensajeChat sistema(String texto) {
        return new MensajeChat("system", texto, List.of(), null);
    }

    public static MensajeChat usuario(String texto) {
        return new MensajeChat("user", texto, List.of(), null);
    }

    public static MensajeChat asistente(String texto) {
        return new MensajeChat("assistant", texto, List.of(), null);
    }

    public static MensajeChat resultado(String herramienta, String texto) {
        return new MensajeChat("tool", texto, List.of(), herramienta);
    }
}
