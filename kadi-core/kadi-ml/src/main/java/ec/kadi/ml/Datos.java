package ec.kadi.ml;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.log1p;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.when;

import ec.kadi.ml.modelos.Candidato;
import java.util.ArrayList;
import java.util.List;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Selección y preparación de las variables de {@code /processed/features} para MLlib. */
public final class Datos {

    /** Variables numéricas del modelo (todas disponibles al cierre de la semana). */
    public static final String[] NUMERICAS = {
            "casos", "tasa_100k", "casos_lag1", "casos_lag2", "casos_lag3", "casos_lag4",
            "tasa_lag1", "tasa_lag2", "tasa_lag3", "tasa_lag4", "casos_acum_4s", "razon_umbral", "brote",
            "log_casos", "log_casos_lag1", "tendencia_1s", "tendencia_4s",
            "brote_lag1", "razon_umbral_lag1", "semanas_desde_brote",
            "lluvia_mm", "lluvia_lag1", "lluvia_lag2", "lluvia_lag3", "lluvia_lag4",
            "lluvia_acum_2s", "lluvia_acum_4s", "lluvia_anomalia",
            "agua_estancada_pct", "agua_lag1", "agua_lag2", "agua_max_4s",
            "temp_media_c", "humedad_media_pct", "temp_lag1", "humedad_lag1", "temp_media_4s", "humedad_media_4s",
            "densidad_hab_km2", "vecinos_tasa_lag1", "sin_semana", "cos_semana",
    };

    /** Variables de agua: sin dato del radar se toman como 0 (sin agua detectada). */
    private static final String[] AGUA = {"agua_estancada_pct", "agua_lag1", "agua_lag2", "agua_max_4s"};

    private Datos() {
    }

    /**
     * Filas de una enfermedad con etiqueta para el horizonte indicado: {@code label} = brote
     * dentro de {@code horizonte} semanas.
     */
    public static Dataset<Row> preparar(Dataset<Row> features, String enfermedad, int horizonte) {
        return seleccionar(features.filter(col("brote_h" + horizonte).isNotNull()), enfermedad,
                col("brote_h" + horizonte).cast("double"));
    }

    /** Las mismas variables, sin exigir etiqueta: para predecir semanas recientes (streaming). */
    public static Dataset<Row> paraPrediccion(Dataset<Row> features, String enfermedad) {
        return seleccionar(features, enfermedad, lit(null).cast("double"));
    }

    private static Dataset<Row> seleccionar(Dataset<Row> features, String enfermedad, Column etiqueta) {
        Dataset<Row> df = features
                .filter(col("enfermedad").equalTo(enfermedad))
                .withColumn("razon_umbral", round(col("casos").divide(col("umbral").plus(1)), 4))
                // escala logarítmica: que una provincia con miles de casos no aplaste a una con decenas
                .withColumn("log_casos", round(log1p(col("casos")), 4))
                .withColumn("log_casos_lag1", round(log1p(col("casos_lag1")), 4))
                // tendencia: cuánto sube (o baja) la semana frente a la anterior y frente al promedio de 4 semanas
                .withColumn("tendencia_1s", round(log1p(col("casos")).minus(log1p(col("casos_lag1"))), 4))
                .withColumn("tendencia_4s", round(log1p(col("casos")).minus(log1p(col("casos_acum_4s").divide(4))), 4));
        for (String agua : AGUA) {
            df = df.withColumn(agua, coalesce(col(agua), lit(0.0)));
        }
        List<Column> columnas = new ArrayList<>(List.of(
                col("enfermedad"), col("cod_provincia"), col("anio"), col("semana"), col("idx"), col("region"),
                etiqueta.as(Candidato.LABEL)));
        for (String n : NUMERICAS) {
            columnas.add(col(n).cast("double").as(n));
        }
        return df.select(columnas.toArray(Column[]::new));
    }

    /**
     * Agrega la columna de pesos: cada brote pesa (no brotes / brotes) para compensar el
     * desbalance de clases del conjunto de entrenamiento.
     */
    public static Dataset<Row> conPesos(Dataset<Row> entrenamiento) {
        long positivos = entrenamiento.filter(col(Candidato.LABEL).equalTo(1.0)).count();
        long negativos = entrenamiento.count() - positivos;
        double pesoPositivo = positivos == 0 ? 1.0 : (double) negativos / positivos;
        return entrenamiento.withColumn(Candidato.PESO,
                when(col(Candidato.LABEL).equalTo(1.0), lit(pesoPositivo)).otherwise(lit(1.0)));
    }
}
