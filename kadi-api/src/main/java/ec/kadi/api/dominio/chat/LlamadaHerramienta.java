package ec.kadi.api.dominio.chat;

import java.util.Map;

/** Pedido del modelo de lenguaje de ejecutar una herramienta con estos argumentos. */
public record LlamadaHerramienta(String nombre, Map<String, Object> argumentos) {

    public LlamadaHerramienta {
        argumentos = argumentos == null ? Map.of() : Map.copyOf(argumentos);
    }
}
