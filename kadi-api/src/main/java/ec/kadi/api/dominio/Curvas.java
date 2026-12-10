package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Curvas ROC y precisión-recall del modelo ganador de una enfermedad y un horizonte, para la
 * página de rendimiento del dashboard. Se calculan con las predicciones fuera de muestra que
 * guarda kadi-ml: validación walk-forward (2022-2024, cada año con un modelo entrenado con los
 * anteriores) y prueba (2025 en adelante, con el modelo entrenado hasta 2024).
 */
public record Curvas(String enfermedad, int horizonte, String modelo, Double umbral, List<Conjunto> conjuntos) {

    /** Años de cada conjunto, iguales a los de kadi-ml. */
    public static final int VALIDACION_DESDE = 2022;
    public static final int VALIDACION_HASTA = 2024;
    public static final int PRUEBA_DESDE = 2025;

    /** Puntos que se devuelven por curva como máximo (las curvas completas tienen miles). */
    public static final int MAX_PUNTOS = 200;

    public Curvas {
        conjuntos = List.copyOf(conjuntos);
    }

    /** Probabilidad del modelo y etiqueta real de una provincia y semana. */
    public record Observacion(int anio, double probabilidad, boolean brote) {
    }

    /**
     * Un punto de las dos curvas: con alerta desde {@code umbral}, la tasa de falsos positivos,
     * el recall (sensibilidad) y la precisión.
     */
    public record Punto(double umbral, double fpr, double recall, double precision) {
    }

    /**
     * Curvas de un conjunto. {@code operacion} es el punto con el umbral del modelo, el que usa el
     * dashboard para decidir el nivel alto; {@code prevalencia} es la precisión de alertar al azar.
     */
    public record Conjunto(String conjunto, int desde, int hasta, int positivos, int negativos,
                           double prevalencia, double aucRoc, double aucPr, Punto operacion, List<Punto> puntos) {
        public Conjunto {
            puntos = List.copyOf(puntos);
        }
    }

    /** Arma las curvas de validación y prueba; un conjunto sin observaciones no aparece. */
    public static Curvas de(String enfermedad, int horizonte, String modelo, Double umbral, List<Observacion> todas) {
        List<Conjunto> conjuntos = new ArrayList<>();
        List<Observacion> validacion = todas.stream()
                .filter(o -> o.anio() >= VALIDACION_DESDE && o.anio() <= VALIDACION_HASTA).toList();
        List<Observacion> prueba = todas.stream().filter(o -> o.anio() >= PRUEBA_DESDE).toList();
        if (!validacion.isEmpty()) {
            conjuntos.add(calcular("validacion", VALIDACION_DESDE, VALIDACION_HASTA, validacion, umbral, MAX_PUNTOS));
        }
        if (!prueba.isEmpty()) {
            int hasta = prueba.stream().mapToInt(Observacion::anio).max().orElse(PRUEBA_DESDE);
            conjuntos.add(calcular("prueba", PRUEBA_DESDE, hasta, prueba, umbral, MAX_PUNTOS));
        }
        return new Curvas(enfermedad, horizonte, modelo, umbral, conjuntos);
    }

    /**
     * Recorre las observaciones de mayor a menor probabilidad; cada probabilidad distinta es un
     * umbral. El AUC ROC se integra con trapecios y el AUC PR es la precisión promedio (suma de
     * precisión por cada aumento del recall), que no interpola de forma optimista entre puntos.
     */
    public static Conjunto calcular(String nombre, int desde, int hasta, List<Observacion> observaciones,
                                    Double umbral, int maxPuntos) {
        List<Observacion> orden = new ArrayList<>(observaciones);
        orden.sort(Comparator.comparingDouble(Observacion::probabilidad).reversed());
        int positivos = (int) orden.stream().filter(Observacion::brote).count();
        int negativos = orden.size() - positivos;

        List<Punto> puntos = new ArrayList<>();
        puntos.add(new Punto(1.0, 0.0, 0.0, 1.0));
        double aucRoc = 0;
        double aucPr = 0;
        double fprPrevio = 0;
        double recallPrevio = 0;
        int vp = 0;
        int fp = 0;
        int i = 0;
        while (i < orden.size()) {
            double p = orden.get(i).probabilidad();
            while (i < orden.size() && orden.get(i).probabilidad() == p) {
                if (orden.get(i).brote()) {
                    vp++;
                } else {
                    fp++;
                }
                i++;
            }
            double recall = positivos == 0 ? 0 : (double) vp / positivos;
            double fpr = negativos == 0 ? 0 : (double) fp / negativos;
            double precision = (double) vp / (vp + fp);
            aucRoc += (fpr - fprPrevio) * (recall + recallPrevio) / 2;
            aucPr += (recall - recallPrevio) * precision;
            puntos.add(new Punto(p, fpr, recall, precision));
            fprPrevio = fpr;
            recallPrevio = recall;
        }
        Punto operacion = umbral == null ? null : operacion(orden, umbral, positivos, negativos);
        double prevalencia = orden.isEmpty() ? 0 : (double) positivos / orden.size();
        return new Conjunto(nombre, desde, hasta, positivos, negativos, prevalencia,
                redondear(aucRoc), redondear(aucPr), operacion, reducir(puntos, maxPuntos));
    }

    private static Punto operacion(List<Observacion> orden, double umbral, int positivos, int negativos) {
        int vp = 0;
        int fp = 0;
        for (Observacion o : orden) {
            if (o.probabilidad() >= umbral) {
                if (o.brote()) {
                    vp++;
                } else {
                    fp++;
                }
            }
        }
        return new Punto(umbral,
                negativos == 0 ? 0 : redondear((double) fp / negativos),
                positivos == 0 ? 0 : redondear((double) vp / positivos),
                vp + fp == 0 ? 1.0 : redondear((double) vp / (vp + fp)));
    }

    /** Se queda con puntos repartidos a lo largo de la curva, siempre con el primero y el último. */
    static List<Punto> reducir(List<Punto> puntos, int maximo) {
        List<Punto> salida = new ArrayList<>();
        if (puntos.size() <= maximo) {
            puntos.forEach(p -> salida.add(redondear(p)));
            return salida;
        }
        double paso = (double) (puntos.size() - 1) / (maximo - 1);
        for (int k = 0; k < maximo; k++) {
            salida.add(redondear(puntos.get((int) Math.round(k * paso))));
        }
        return salida;
    }

    private static Punto redondear(Punto p) {
        return new Punto(redondear(p.umbral()), redondear(p.fpr()), redondear(p.recall()), redondear(p.precision()));
    }

    private static double redondear(double valor) {
        return Math.round(valor * 10_000) / 10_000.0;
    }
}
