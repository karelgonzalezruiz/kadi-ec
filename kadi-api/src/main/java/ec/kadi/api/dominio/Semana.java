package ec.kadi.api.dominio;

import java.time.LocalDate;

/** Semana epidemiológica (domingo a sábado) con su índice correlativo. */
public record Semana(int anio, int semana, int idx, LocalDate inicio, LocalDate fin) {

    /**
     * Domingo en que empieza una semana epidemiológica: la semana 1 es la de domingo a sábado
     * que contiene el 4 de enero (criterio del MSP, igual al calendario de la ingesta).
     */
    public static LocalDate inicioDe(int anio, int semana) {
        return LocalDate.of(anio, 1, 4)
                .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.SUNDAY))
                .plusWeeks(semana - 1L);
    }

    /** Clave ordenable año·100 + semana, la que usan los filtros {@code desde} y {@code hasta}. */
    public static int clave(int anio, int semana) {
        return anio * 100 + semana;
    }

    /** Lee "2024-14" como 202414. */
    public static int clave(String texto) {
        String[] partes = texto.trim().split("-");
        if (partes.length != 2) {
            throw new IllegalArgumentException("Semana inválida (se espera año-semana, por ejemplo 2024-14): " + texto);
        }
        int anio = Integer.parseInt(partes[0]);
        int semana = Integer.parseInt(partes[1]);
        if (semana < 1 || semana > 53) {
            throw new IllegalArgumentException("Semana fuera de rango: " + texto);
        }
        return clave(anio, semana);
    }
}
