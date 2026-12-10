package ec.kadi.ml;

import static org.apache.spark.ml.functions.vector_to_array;
import static org.apache.spark.sql.functions.col;

import ec.kadi.ml.modelos.Candidato;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.spark.ml.Pipeline;
import org.apache.spark.ml.PipelineModel;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.Transformer;
import org.apache.spark.ml.classification.GBTClassificationModel;
import org.apache.spark.ml.classification.RandomForestClassificationModel;
import org.apache.spark.ml.feature.Imputer;
import org.apache.spark.ml.feature.OneHotEncoder;
import org.apache.spark.ml.feature.StringIndexer;
import org.apache.spark.ml.feature.VectorAssembler;
import org.apache.spark.ml.linalg.Vector;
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

    /** Las 10 variables con más peso en un modelo de árboles; vacío para la regresión logística. */
    public static String importancias(PipelineModel modelo) {
        Transformer ultimo = modelo.stages()[modelo.stages().length - 1];
        Vector importancias;
        if (ultimo instanceof RandomForestClassificationModel rf) {
            importancias = rf.featureImportances();
        } else if (ultimo instanceof GBTClassificationModel gbt) {
            importancias = gbt.featureImportances();
        } else {
            return "";
        }
        double[] valores = importancias.toArray();
        return IntStream.range(0, valores.length)
                .boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> -valores[i]))
                .limit(10)
                .map(i -> (i < Datos.NUMERICAS.length ? Datos.NUMERICAS[i] : "region")
                        + "=" + String.format(java.util.Locale.ROOT, "%.3f", valores[i]))
                .collect(Collectors.joining(";"));
    }
}
