package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Regresión logística de producción exportada por kadi-ml, evaluada en Java.
 *
 * <p>z = intercepto + Σ coeficiente·valor + coeficiente de la región; probabilidad = 1/(1+e^−z).
 * Un valor ausente se reemplaza por la mediana de entrenamiento, igual que el Imputer del
 * pipeline. El aporte de una variable es coeficiente·(valor − promedio de entrenamiento): cuánto
 * sube o baja el riesgo (en log-odds) respecto de una semana típica.
 */
public record ModeloLineal(String enfermedad, int horizonte, double umbral, double intercepto,
                           List<Variable> variables, Map<String, Double> regiones) {

    /** Una variable del modelo con su coeficiente y sus valores de referencia. */
    public record Variable(String nombre, double coeficiente, double mediana, double media) {
    }

    /** Lo que aporta una variable a una predicción concreta. */
    public record Aporte(String variable, String descripcion, Double valor, double promedio, double aporte) {
    }

    /** Resultado de evaluar el modelo sobre una provincia y semana. */
    public record Evaluacion(double probabilidad, String nivel, double umbral, List<Aporte> aportes) {

        /** Los aportes que más suben el riesgo, de mayor a menor. */
        public List<Aporte> principalesAFavor(int n) {
            return aportes.stream().filter(a -> a.aporte() > 0)
                    .sorted(Comparator.comparingDouble(Aporte::aporte).reversed()).limit(n).toList();
        }
    }

    public ModeloLineal {
        variables = List.copyOf(variables);
        regiones = Map.copyOf(regiones);
    }

    public Evaluacion evaluar(Map<String, Double> valores, String region) {
        double z = intercepto + regiones.getOrDefault(region, 0.0);
        List<Aporte> aportes = new ArrayList<>();
        for (Variable v : variables) {
            Double valor = valores.get(v.nombre());
            double x = valor == null || valor.isNaN() ? v.mediana() : valor;
            z += v.coeficiente() * x;
            aportes.add(new Aporte(v.nombre(), Etiquetas.de(v.nombre()), valor, v.media(),
                    v.coeficiente() * (x - v.media())));
        }
        aportes.sort(Comparator.comparingDouble((Aporte a) -> Math.abs(a.aporte())).reversed());
        double probabilidad = 1.0 / (1.0 + Math.exp(-z));
        return new Evaluacion(probabilidad, Niveles.de(probabilidad, umbral), umbral, aportes);
    }

    /**
     * Escenario del simulador sobre los valores observados de una semana.
     *
     * @param factorLluvia multiplica la lluvia de la semana y de las 4 anteriores (1 = sin cambio)
     * @param aguaPct agua estancada de la semana en % del área (nulo = sin cambio)
     * @param deltaTemperatura grados que se suman a la temperatura media (0 = sin cambio)
     * @param deltaHumedad puntos que se suman a la humedad media (0 = sin cambio)
     */
    public record Escenario(double factorLluvia, Double aguaPct, double deltaTemperatura, double deltaHumedad) {

        public Escenario {
            if (factorLluvia < 0 || factorLluvia > 10) {
                throw new IllegalArgumentException("El factor de lluvia debe estar entre 0 y 10");
            }
            if (aguaPct != null && (aguaPct < 0 || aguaPct > 100)) {
                throw new IllegalArgumentException("El agua estancada debe estar entre 0 y 100 %");
            }
            if (Math.abs(deltaTemperatura) > 10 || Math.abs(deltaHumedad) > 50) {
                throw new IllegalArgumentException("Cambio de temperatura o humedad fuera de rango");
            }
        }

        private static final String[] LLUVIAS = {"lluvia_mm", "lluvia_lag1", "lluvia_lag2", "lluvia_lag3",
                "lluvia_lag4", "lluvia_acum_2s", "lluvia_acum_4s"};
        private static final String[] TEMPERATURAS = {"temp_media_c", "temp_lag1", "temp_media_4s"};
        private static final String[] HUMEDADES = {"humedad_media_pct", "humedad_lag1", "humedad_media_4s"};

        /** Aplica el escenario y devuelve los valores modificados. */
        public Map<String, Double> aplicar(Map<String, Double> observados) {
            Map<String, Double> v = new HashMap<>(observados);
            Double lluvia = observados.get("lluvia_mm");
            Double anomalia = observados.get("lluvia_anomalia");
            for (String n : LLUVIAS) {
                v.computeIfPresent(n, (k, x) -> x * factorLluvia);
            }
            if (lluvia != null && anomalia != null) {
                // la anomalía conserva el promedio histórico: anomalía = lluvia − promedio
                v.put("lluvia_anomalia", lluvia * factorLluvia - (lluvia - anomalia));
            }
            if (aguaPct != null) {
                v.put("agua_estancada_pct", aguaPct);
                v.put("agua_max_4s", Math.max(aguaPct, observados.getOrDefault("agua_max_4s", 0.0)));
            }
            for (String n : TEMPERATURAS) {
                v.computeIfPresent(n, (k, x) -> x + deltaTemperatura);
            }
            for (String n : HUMEDADES) {
                v.computeIfPresent(n, (k, x) -> Math.max(0, Math.min(100, x + deltaHumedad)));
            }
            return v;
        }
    }
}
