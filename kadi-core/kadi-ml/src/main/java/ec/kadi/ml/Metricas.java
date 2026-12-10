package ec.kadi.ml;

import java.util.List;

/**
 * Métricas de clasificación a partir de pares (probabilidad, etiqueta) y elección del
 * umbral de decisión.
 *
 * <p>El umbral se elige para maximizar F2, que pesa el recall el doble que la precisión:
 * en salud pública un brote no detectado cuesta mucho más que una falsa alarma.
 */
public final class Metricas {

    private Metricas() {
    }

    /** Probabilidad estimada de brote y etiqueta real (1 = brote). */
    public record Punto(double score, int etiqueta) {
    }

    public record Resumen(double umbral, long vp, long fp, long fn, long vn,
                          double recall, double precision, double f1, double f2) {
    }

    public static Resumen evaluar(List<Punto> puntos, double umbral) {
        long vp = 0;
        long fp = 0;
        long fn = 0;
        long vn = 0;
        for (Punto p : puntos) {
            boolean alerta = p.score() >= umbral;
            if (p.etiqueta() == 1) {
                if (alerta) {
                    vp++;
                } else {
                    fn++;
                }
            } else if (alerta) {
                fp++;
            } else {
                vn++;
            }
        }
        double recall = dividir(vp, vp + fn);
        double precision = dividir(vp, vp + fp);
        return new Resumen(umbral, vp, fp, fn, vn, recall, precision,
                fBeta(precision, recall, 1), fBeta(precision, recall, 2));
    }

    /** Umbral entre 0,01 y 0,99 (pasos de 0,01) con el mayor F2. */
    public static double mejorUmbralF2(List<Punto> puntos) {
        double mejor = 0.5;
        double mejorF2 = -1;
        for (int i = 1; i <= 99; i++) {
            double umbral = i / 100.0;
            double f2 = evaluar(puntos, umbral).f2();
            if (f2 > mejorF2) {
                mejorF2 = f2;
                mejor = umbral;
            }
        }
        return mejor;
    }

    static double fBeta(double precision, double recall, double beta) {
        double b2 = beta * beta;
        double denominador = b2 * precision + recall;
        return denominador == 0 ? 0 : (1 + b2) * precision * recall / denominador;
    }

    private static double dividir(long a, long b) {
        return b == 0 ? 0 : (double) a / b;
    }
}
