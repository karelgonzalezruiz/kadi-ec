package ec.kadi.api.dominio;

/** Niveles de riesgo; los mismos cortes que usan el modelo y el streaming (kadi-common). */
public final class Niveles {

    /** Desde aquí hay aviso. Empieza pronto para que se escapen pocos brotes. */
    public static final double MEDIO = 0.15;

    private Niveles() {
    }

    /** Alto: sobre el umbral (50 %, un brote es más probable que no); medio: desde 15 %; bajo: el resto. */
    public static String de(double probabilidad, double umbral) {
        if (probabilidad >= umbral) {
            return "alto";
        }
        return probabilidad >= MEDIO ? "medio" : "bajo";
    }
}
