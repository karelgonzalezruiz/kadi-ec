package ec.kadi.api.dominio;

/** Niveles de riesgo del plan (sección 5.5). */
public final class Niveles {

    private Niveles() {
    }

    /** Alto: sobre el umbral; medio: entre la mitad del umbral y el umbral; bajo: el resto. */
    public static String de(double probabilidad, double umbral) {
        if (probabilidad >= umbral) {
            return "alto";
        }
        return probabilidad >= umbral / 2 ? "medio" : "bajo";
    }
}
