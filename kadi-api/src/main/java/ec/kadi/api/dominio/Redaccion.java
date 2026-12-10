package ec.kadi.api.dominio;

/**
 * Texto en lenguaje natural que acompaña una explicación.
 *
 * @param fuente {@code ollama} si lo redactó el modelo de lenguaje local, {@code plantilla} si se
 *               usó el texto fijo (Ollama apagado, lento o con una cifra que no estaba en los datos)
 * @param modelo modelo de lenguaje usado, o nulo con la plantilla
 */
public record Redaccion(String texto, String fuente, String modelo, Explicacion explicacion) {

    public static final String OLLAMA = "ollama";
    public static final String PLANTILLA = "plantilla";
}
