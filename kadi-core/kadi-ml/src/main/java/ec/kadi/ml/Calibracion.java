package ec.kadi.ml;

import static org.apache.spark.sql.functions.exp;
import static org.apache.spark.sql.functions.greatest;
import static org.apache.spark.sql.functions.least;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.log;

import java.util.List;
import org.apache.spark.sql.Column;

/**
 * Corrige la probabilidad de un modelo para que se parezca a la frecuencia real: si dice 60 %,
 * que ocurra unas 60 de cada 100 veces (calibración de Platt).
 *
 * <p>Hace falta porque los modelos se entrenan con las semanas de brote sobreponderadas, lo que
 * infla la probabilidad. La corregida es 1/(1+e^−z), con z = a + b·logit(p): no cambia el orden
 * de las provincias, solo la escala.
 */
public record Calibracion(double a, double b) {

    /** Punto de corte del riesgo alto: es más probable que haya brote a que no. */
    public static final double CORTE = 0.5;

    private static final Calibracion IDENTIDAD = new Calibracion(0, 1);
    private static final double EXTREMO = 1e-6;
    private static final int ITERACIONES = 100;

    /** Ajusta a y b por máxima verosimilitud (Newton con paso acotado). */
    public static Calibracion ajustar(List<Metricas.Punto> puntos) {
        long positivos = puntos.stream().filter(p -> p.etiqueta() == 1).count();
        if (positivos == 0 || positivos == puntos.size()) {
            return IDENTIDAD;
        }
        double a = 0;
        double b = 1;
        for (int i = 0; i < ITERACIONES; i++) {
            double ga = 0;
            double gb = 0;
            double haa = 1e-9;
            double hab = 0;
            double hbb = 1e-9;
            for (Metricas.Punto p : puntos) {
                double x = logit(p.score());
                double q = sigmoide(a + b * x);
                double w = q * (1 - q);
                ga += q - p.etiqueta();
                gb += (q - p.etiqueta()) * x;
                haa += w;
                hab += w * x;
                hbb += w * x * x;
            }
            double det = haa * hbb - hab * hab;
            double da = (hbb * ga - hab * gb) / det;
            double db = (haa * gb - hab * ga) / det;
            double paso = 1 / Math.max(1, Math.max(Math.abs(da), Math.abs(db)));
            a -= paso * da;
            b -= paso * db;
            if (Math.abs(da) + Math.abs(db) < 1e-9) {
                break;
            }
        }
        // con b ≤ 0 la corrección invertiría el orden: el modelo no separa y es mejor no tocarlo
        return Double.isFinite(a) && b > 0 ? new Calibracion(a, b) : IDENTIDAD;
    }

    public double aplicar(double p) {
        return sigmoide(a + b * logit(p));
    }

    public Column columna(Column p) {
        Column dentro = least(greatest(p, lit(EXTREMO)), lit(1 - EXTREMO));
        Column z = lit(a).plus(lit(b).multiply(log(dentro.divide(lit(1).minus(dentro)))));
        return lit(1).divide(lit(1).plus(exp(z.multiply(-1))));
    }

    private static double logit(double p) {
        double dentro = Math.min(Math.max(p, EXTREMO), 1 - EXTREMO);
        return Math.log(dentro / (1 - dentro));
    }

    private static double sigmoide(double z) {
        return 1 / (1 + Math.exp(-z));
    }
}
