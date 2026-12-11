package ec.kadi.api.dominio;

import java.time.LocalDate;

/**
 * Una semana de la serie de casos frente a lluvia, de una provincia o del país.
 *
 * <p>En la serie nacional, {@code casos} y {@code umbral} son sumas de las provincias, el
 * clima es el promedio provincial y {@code provinciasEnBrote} cuenta las provincias en brote;
 * {@code brote}, {@code probabilidad} y {@code nivel} solo existen en la serie provincial.
 */
public record PuntoSerie(
        int anio,
        int semana,
        LocalDate inicio,
        Double casos,
        Double umbral,
        Integer brote,
        Integer provinciasEnBrote,
        Double lluviaMm,
        Double lluviaAnomalia,
        Double tempMediaC,
        Double humedadMediaPct,
        Double aguaEstancadaPct,
        Double probabilidad,
        String nivel,
        Boolean estimada) {
}
