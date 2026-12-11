package ec.kadi.common;

/**
 * Niveles de riesgo según la probabilidad de brote. El medio empieza pronto para que se escapen
 * pocos brotes (en salud pública importa más el recall); el alto, donde el brote ya es más
 * probable que no, para que la alerta sea creíble.
 */
public final class Niveles {

    public static final double ALTO = 0.5;
    public static final double MEDIO = 0.15;

    private Niveles() {
    }

    public static String de(double probabilidad) {
        if (probabilidad >= ALTO) {
            return "alto";
        }
        return probabilidad >= MEDIO ? "medio" : "bajo";
    }
}
