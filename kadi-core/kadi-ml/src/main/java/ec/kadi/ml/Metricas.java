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

    /**
     * Umbral entre 0,01 y 0,99 (pasos de 0,01) con el mayor F2, exigiendo una precisión de
     * al menos el doble de la proporción de brotes p (con tope (1 + p) / 2 cuando p es alta).
     * Sin ese piso, F2 premia alertar casi todas las semanas cuando los brotes son raros. Si
     * ningún umbral alcanza el piso, se usa el de mayor F2.
     */
    public static double mejorUmbralF2(List<Punto> puntos) {
        long positivos = puntos.stream().filter(p -> p.etiqueta() == 1).count();
        double p = puntos.isEmpty() ? 0 : (double) positivos / puntos.size();
        double precisionMinima = Math.min(2 * p, (1 + p) / 2);
        double conPiso = buscar(puntos, precisionMinima);
        return Double.isNaN(conPiso) ? buscar(puntos, 0) : conPiso;
    }

    private static double buscar(List<Punto> puntos, double precisionMinima) {
        double mejor = Double.NaN;
        double mejorF2 = -1;
        for (int i = 1; i <= 99; i++) {
            double umbral = i / 100.0;
            Resumen r = evaluar(puntos, umbral);
            if (r.vp() + r.fp() > 0 && r.precision() >= precisionMinima && r.f2() > mejorF2) {
                mejorF2 = r.f2();
                mejor = umbral;
            }
        }
        return mejor;
    }

    /** Proporción de semanas en las que se emite una alerta. */
    public static double tasaAlertas(Resumen r) {
        long total = r.vp() + r.fp() + r.fn() + r.vn();
        return dividir(r.vp() + r.fp(), total);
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
