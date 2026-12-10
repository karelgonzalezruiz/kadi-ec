package ec.kadi.api.dominio.chat;

import java.util.List;

/**
 * Respuesta del chat analista.
 *
 * @param herramientas herramientas consultadas, en orden (para mostrar de dónde salen los datos)
 * @param verificada verdadero si cada cifra de la respuesta aparece en los resultados de las herramientas
 *                   o en la pregunta
 * @param modelo modelo de lenguaje que respondió
 */
public record RespuestaAnalista(String respuesta, List<String> herramientas, boolean verificada, String modelo) {

    public RespuestaAnalista {
        herramientas = List.copyOf(herramientas);
    }
}
