package ec.kadi.ml;

import static org.apache.spark.ml.functions.vector_to_array;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.stddev;

import ec.kadi.ml.modelos.Candidato;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Comparator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.spark.ml.Pipeline;
import org.apache.spark.ml.PipelineModel;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.Transformer;
import org.apache.spark.ml.classification.GBTClassificationModel;
import org.apache.spark.ml.classification.LogisticRegressionModel;
import org.apache.spark.ml.classification.RandomForestClassificationModel;
import org.apache.spark.ml.feature.Imputer;
import org.apache.spark.ml.feature.OneHotEncoder;
import org.apache.spark.ml.feature.StringIndexer;
import org.apache.spark.ml.feature.VectorAssembler;
import org.apache.spark.ml.linalg.Vector;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Pipeline común: imputación por mediana (aprendida en entrenamiento), codificación de la
 * región, ensamblado del vector de variables y el clasificador del candidato. Se usa igual
 * en entrenamiento y en streaming, así que las transformaciones no pueden divergir.
 */
public final class Entrenamiento {

    private static final String[] IMPUTADAS = Arrays.stream(Datos.NUMERICAS)
            .map(n -> n + "_imp").toArray(String[]::new);

    private Entrenamiento() {
    }

    public static Pipeline pipeline(Candidato candidato) {
        Imputer imputer = new Imputer()
                .setInputCols(Datos.NUMERICAS)
                .setOutputCols(IMPUTADAS)
                .setStrategy("median");
        StringIndexer region = new StringIndexer()
                .setInputCol("region")
                .setOutputCol("region_idx")
                .setHandleInvalid("keep");
        OneHotEncoder regionVec = new OneHotEncoder()
                .setInputCols(new String[] {"region_idx"})
                .setOutputCols(new String[] {"region_vec"});
        String[] entradas = Arrays.copyOf(IMPUTADAS, IMPUTADAS.length + 1);
        entradas[IMPUTADAS.length] = "region_vec";
        VectorAssembler ensamblador = new VectorAssembler()
                .setInputCols(entradas)
                .setOutputCol(Candidato.FEATURES);
        return new Pipeline().setStages(new PipelineStage[] {
                imputer, region, regionVec, ensamblador, candidato.clasificador()});
    }

    public static PipelineModel entrenar(Candidato candidato, Dataset<Row> entrenamiento) {
        return pipeline(candidato).fit(Datos.conPesos(entrenamiento));
    }

    /** Predicciones con la probabilidad de brote en la columna {@code score}. */
    public static Dataset<Row> puntuar(PipelineModel modelo, Dataset<Row> datos) {
        return modelo.transform(datos)
                .withColumn("score", vector_to_array(col("probability"), "float64").getItem(1))
                .select("enfermedad", "cod_provincia", "anio", "semana", "idx", Candidato.LABEL, "score");
    }

    /** Puntúa con uno o varios modelos y promedia sus probabilidades (ensamble). */
    public static Dataset<Row> puntuarPromedio(List<PipelineModel> modelos, Dataset<Row> datos) {
        List<Dataset<Row>> partes = new ArrayList<>();
        for (PipelineModel m : modelos) {
            partes.add(puntuar(m, datos));
        }
        return promedio(partes);
    }

    /** Promedia la columna {@code score} de varias predicciones sobre las mismas filas. */
    public static Dataset<Row> promedio(List<Dataset<Row>> predicciones) {
        if (predicciones.size() == 1) {
            return predicciones.get(0);
        }
        String[] claves = {"enfermedad", "cod_provincia", "anio", "semana", "idx"};
        Dataset<Row> unidas = predicciones.get(0).withColumnRenamed("score", "score_0");
        Column suma = col("score_0");
        for (int i = 1; i < predicciones.size(); i++) {
            unidas = unidas.join(predicciones.get(i).drop(Candidato.LABEL).withColumnRenamed("score", "score_" + i), claves);
            suma = suma.plus(col("score_" + i));
        }
        return unidas.withColumn("score", suma.divide(predicciones.size()))
                .select("enfermedad", "cod_provincia", "anio", "semana", "idx", Candidato.LABEL, "score");
    }

    /**
     * Las 10 variables con más peso. En los árboles, su importancia propia; en la regresión
     * logística, |coeficiente| × desviación estándar de la variable en entrenamiento (el
     * efecto de moverla una desviación), normalizado para que sume 1.
     */
    public static String importancias(PipelineModel modelo, Dataset<Row> entrenamiento) {
        Transformer ultimo = modelo.stages()[modelo.stages().length - 1];
        double[] valores;
        if (ultimo instanceof RandomForestClassificationModel rf) {
            valores = rf.featureImportances().toArray();
        } else if (ultimo instanceof GBTClassificationModel gbt) {
            valores = gbt.featureImportances().toArray();
        } else if (ultimo instanceof LogisticRegressionModel lr) {
            valores = efectosLogistica(lr.coefficients(), entrenamiento);
        } else {
            return "";
        }
        return IntStream.range(0, valores.length)
                .boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> -valores[i]))
                .limit(10)
                .map(i -> (i < Datos.NUMERICAS.length ? Datos.NUMERICAS[i] : "region")
                        + "=" + String.format(java.util.Locale.ROOT, "%.3f", valores[i]))
                .collect(Collectors.joining(";"));
    }

    private static double[] efectosLogistica(Vector coeficientes, Dataset<Row> entrenamiento) {
        Column[] desviaciones = Arrays.stream(Datos.NUMERICAS).map(n -> stddev(col(n))).toArray(Column[]::new);
        Row sd = entrenamiento.agg(desviaciones[0], Arrays.copyOfRange(desviaciones, 1, desviaciones.length)).first();
        double[] coef = coeficientes.toArray();
        double[] efectos = new double[coef.length];
        double suma = 0;
        for (int i = 0; i < Datos.NUMERICAS.length; i++) {
            double desviacion = sd.isNullAt(i) ? 0 : sd.getDouble(i);
            efectos[i] = Math.abs(coef[i]) * desviacion;
            suma += efectos[i];
        }
        if (suma > 0) {
            for (int i = 0; i < Datos.NUMERICAS.length; i++) {
                efectos[i] /= suma;
            }
        }
        return efectos;
    }
}
