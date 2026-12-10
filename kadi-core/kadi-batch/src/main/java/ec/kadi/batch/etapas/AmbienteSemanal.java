package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.when;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Clima, lluvia y agua estancada por provincia y semana, desde 2020.
 *
 * <p>La lluvia sale de CHIRPS. La copia de CHIRPS en Earth Engine llega con meses de
 * retraso; para esas semanas se usa la precipitación de Open-Meteo reescalada a CHIRPS con
 * un factor por provincia, y se indica en {@code lluvia_fuente}.
 */
public final class AmbienteSemanal extends Etapa {

    private static final int ANIO_INICIO = 2020;

    public AmbienteSemanal(Contexto ctx) {
        super(ctx);
    }

    @Override
    public String nombre() {
        return "ambiente_semanal";
    }

    @Override
    protected Dataset<Row> construir() {
        String[] claves = {"cod_provincia", "anio", "semana"};
        Dataset<Row> semanas = ctx.calendario()
                .filter(col("anio").geq(ANIO_INICIO))
                .select("anio", "semana", "idx")
                .crossJoin(ctx.poblacion().select("cod_provincia"))
                .join(ctx.clima(), claves, "left")
                .join(ctx.lluvia(), claves, "left")
                .join(ctx.agua(), claves, "left")
                // sin clima la semana todavía no terminó o no se descargó
                .filter(col("temp_media_c").isNotNull());

        // Open-Meteo (un punto por provincia) mide en otra escala que CHIRPS: se reescala con
        // el cociente CHIRPS / Open-Meteo de cada provincia en las semanas que tienen ambos.
        Dataset<Row> factores = semanas
                .filter(col("lluvia_chirps_mm").isNotNull().and(col("precip_openmeteo_mm").isNotNull()))
                .groupBy("cod_provincia")
                .agg(sum("lluvia_chirps_mm").as("total_chirps"), sum("precip_openmeteo_mm").as("total_openmeteo"))
                .withColumn("factor_lluvia", when(col("total_openmeteo").gt(0),
                        col("total_chirps").divide(col("total_openmeteo"))).otherwise(lit(1.0)))
                .select("cod_provincia", "factor_lluvia");

        return semanas
                .join(factores, new String[] {"cod_provincia"}, "left")
                .withColumn("factor_lluvia", coalesce(col("factor_lluvia"), lit(1.0)))
                .withColumn("lluvia_mm", round(coalesce(col("lluvia_chirps_mm"),
                        col("precip_openmeteo_mm").multiply(col("factor_lluvia"))), 2))
                .withColumn("lluvia_fuente",
                        when(col("lluvia_chirps_mm").isNotNull(), lit("chirps"))
                                .when(col("precip_openmeteo_mm").isNotNull(), lit("openmeteo_ajustada")));
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        exigir(datos.filter(col("lluvia_mm").lt(0)).isEmpty(), "hay lluvia negativa");
        exigir(datos.filter(col("humedad_media_pct").gt(100)).isEmpty(), "hay humedad mayor a 100 %");
        System.out.println("[kadi-batch] fuente de la lluvia por semana:");
        datos.groupBy("lluvia_fuente").count().show(false);
    }
}
