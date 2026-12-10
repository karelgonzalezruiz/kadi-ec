package ec.kadi.api.dominio;

import java.time.Instant;

/** Resumen de lo que tiene cargado KADI, para el encabezado del dashboard. */
public record Estado(
        Semana ultimaSemanaDatos,
        Semana ultimaSemanaPrediccion,
        long provincias,
        long alertasRegistradas,
        Instant ultimaAlerta) {
}
