package ec.kadi.ml;

import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.col;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.spark.ml.PipelineModel;
import org.apache.spark.ml.Transformer;
import org.apache.spark.ml.classification.LogisticRegressionModel;
import org.apache.spark.ml.feature.ImputerModel;
import org.apache.spark.ml.feature.StringIndexerModel;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Exporta la regresión logística entrenada como datos (intercepto, coeficientes, medianas de
 * imputación y promedios de entrenamiento) para que la API pueda explicar cada predicción y
 * simular escenarios sin Spark.
 *
 * <p>Probabilidad = 1 / (1 + e^−z), con z = intercepto + Σ coeficiente·valor + coeficiente de la
 * región. El aporte de una variable a una predicción es coeficiente·(valor − promedio): cuánto
 * empuja esa variable el riesgo de esa provincia y semana respecto de una semana típica.
 */
final class Lineal {

    static final StructType ESQUEMA = new StructType()
            .add("enfermedad", DataTypes.StringType)
            .add("horizonte", DataTypes.IntegerType)
            .add("umbral", DataTypes.DoubleType)
            .add("intercepto", DataTypes.DoubleType)
            .add("variables", DataTypes.createArrayType(new StructType()
                    .add("nombre", DataTypes.StringType)
                    .add("coeficiente", DataTypes.DoubleType)
                    .add("mediana", DataTypes.DoubleType)
                    .add("media", DataTypes.DoubleType)))
            .add("regiones", DataTypes.createArrayType(new StructType()
                    .add("region", DataTypes.StringType)
                    .add("coeficiente", DataTypes.DoubleType)));

    private Lineal() {
    }

    static Row exportar(String enfermedad, int horizonte, double umbral, Calibracion calibracion,
                        PipelineModel modelo, Dataset<Row> entrenamiento) {
        Transformer[] etapas = modelo.stages();
        ImputerModel imputer = (ImputerModel) etapas[0];
        StringIndexerModel indexador = (StringIndexerModel) etapas[1];
        LogisticRegressionModel lr = (LogisticRegressionModel) etapas[etapas.length - 1];

        String[] numericas = Datos.NUMERICAS;
        String[] regiones = indexador.labelsArray()[0];
        // calibrar es z' = a + b·z, así que basta con corregir el intercepto y los coeficientes
        double[] coef = Arrays.stream(lr.coefficients().toArray()).map(c -> calibracion.b() * c).toArray();
        double intercepto = calibracion.a() + calibracion.b() * lr.intercept();
        // OneHotEncoder descarta la última categoría (la de valores desconocidos de handleInvalid=keep)
        if (coef.length != numericas.length + regiones.length) {
            throw new IllegalStateException("Coeficientes inesperados: " + coef.length + " para "
                    + numericas.length + " variables y " + regiones.length + " regiones");
        }

        Row medianas = imputer.surrogateDF().first();
        Dataset<Row> imputado = imputer.transform(entrenamiento);
        Column[] promedios = Arrays.stream(numericas).map(n -> avg(col(n + "_imp"))).toArray(Column[]::new);
        Row medias = imputado.agg(promedios[0], Arrays.copyOfRange(promedios, 1, promedios.length)).first();

        List<Row> variables = new ArrayList<>();
        for (int i = 0; i < numericas.length; i++) {
            Object mediana = medianas.getAs(numericas[i]);
            variables.add(RowFactory.create(numericas[i], coef[i],
                    mediana == null ? 0.0 : ((Number) mediana).doubleValue(),
                    medias.isNullAt(i) ? 0.0 : medias.getDouble(i)));
        }
        List<Row> porRegion = new ArrayList<>();
        for (int j = 0; j < regiones.length; j++) {
            porRegion.add(RowFactory.create(regiones[j], coef[numericas.length + j]));
        }
        return RowFactory.create(enfermedad, horizonte, umbral, intercepto, variables, porRegion);
    }
}
