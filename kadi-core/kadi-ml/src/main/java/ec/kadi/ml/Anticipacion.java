package ec.kadi.ml;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Anticipación: cuántas semanas antes del inicio de un brote alertó el sistema.
 *
 * <p>Un episodio empieza en la semana S cuando hay brote en S y no lo hubo en S−1. Se
 * considera detectado si hubo alguna alerta emitida entre S−ventana y S−1; la anticipación
 * es S menos la semana de la primera de esas alertas.
 */
public final class Anticipacion {

    private Anticipacion() {
    }

    public record Resultado(int episodios, int detectados, double semanasPromedio) {

        public double pctDetectados() {
            return episodios == 0 ? 0 : 100.0 * detectados / episodios;
        }
    }

    /**
     * @param brotes por provincia, semana (índice correlativo) y brote (1) o no (0)
     * @param alertas por provincia, semanas en que se emitió una alerta
     * @param desde primera semana en la que se buscan inicios de brote
     * @param hasta última semana en la que se buscan inicios de brote
     * @param ventana semanas hacia atrás en las que una alerta cuenta
     */
    public static Resultado calcular(Map<String, TreeMap<Integer, Integer>> brotes,
                                     Map<String, Set<Integer>> alertas,
                                     int desde, int hasta, int ventana) {
        int episodios = 0;
        int detectados = 0;
        int sumaSemanas = 0;
        for (Map.Entry<String, TreeMap<Integer, Integer>> provincia : brotes.entrySet()) {
            TreeMap<Integer, Integer> serie = provincia.getValue();
            Set<Integer> alertasProvincia = alertas.getOrDefault(provincia.getKey(), Set.of());
            for (Map.Entry<Integer, Integer> semana : serie.subMap(desde, true, hasta, true).entrySet()) {
                int s = semana.getKey();
                Integer anterior = serie.get(s - 1);
                if (semana.getValue() != 1 || anterior == null || anterior != 0) {
                    continue;
                }
                episodios++;
                for (int t = s - ventana; t < s; t++) {
                    if (alertasProvincia.contains(t)) {
                        detectados++;
                        sumaSemanas += s - t;
                        break;
                    }
                }
            }
        }
        double promedio = detectados == 0 ? 0 : (double) sumaSemanas / detectados;
        return new Resultado(episodios, detectados, promedio);
    }
}
