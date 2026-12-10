package ec.kadi.common;

/**
 * Provincia del Ecuador.
 *
 * @param codigo código DPA del INEC, de dos dígitos ("01" a "24")
 * @param nombre nombre oficial
 * @param region región natural
 */
public record Provincia(String codigo, String nombre, Region region) {
}
