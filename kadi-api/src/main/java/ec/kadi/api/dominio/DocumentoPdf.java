package ec.kadi.api.dominio;

/** Documento PDF generado, con el nombre de archivo sugerido. */
public record DocumentoPdf(String nombre, byte[] contenido) {
}
