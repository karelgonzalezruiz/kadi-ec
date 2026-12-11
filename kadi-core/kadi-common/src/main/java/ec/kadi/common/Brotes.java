package ec.kadi.common;

/** Regla de brote: más casos que el canal endémico y, además, un mínimo de casos en la semana. */
public final class Brotes {

    /**
     * Mínimo de casos en la semana. Donde lo normal es casi cero (leptospirosis en muchas
     * provincias, dengue en la Sierra), un solo caso aislado ya superaría el canal endémico.
     */
    public static final int MINIMO_CASOS = 2;

    private Brotes() {
    }
}
