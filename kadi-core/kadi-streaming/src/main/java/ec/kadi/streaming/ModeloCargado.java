package ec.kadi.streaming;

import ec.kadi.ml.Calibracion;
import java.util.Arrays;
import java.util.List;
import org.apache.spark.ml.PipelineModel;

/**
 * Modelo de producción para una enfermedad y un horizonte, con su umbral de decisión, la
 * calibración que convierte su puntaje en probabilidad y las
 * variables que más pesan (las tres primeras se publican como factores de la alerta). Si el
 * ganador es el ensamble, {@code componentes} tiene los tres modelos y se promedian.
 */
record ModeloCargado(String enfermedad, int horizonte, String nombre, double umbral,
                     Calibracion calibracion, List<PipelineModel> componentes, List<String> factores) {

    static List<String> factores(String importancias) {
        if (importancias == null || importancias.isBlank()) {
            return List.of();
        }
        return Arrays.stream(importancias.split(";"))
                .map(par -> par.split("=")[0])
                .limit(3)
                .toList();
    }

    String nivel(double probabilidad) {
        if (probabilidad >= umbral) {
            return "alto";
        }
        return probabilidad >= umbral / 2 ? "medio" : "bajo";
    }
}
