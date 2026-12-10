package ec.kadi.api.dominio.chat;

import java.util.Map;

/**
 * Herramienta que el modelo de lenguaje puede pedir, con sus parámetros en JSON Schema.
 */
public record Herramienta(String nombre, String descripcion, Map<String, Object> parametros) {
}
