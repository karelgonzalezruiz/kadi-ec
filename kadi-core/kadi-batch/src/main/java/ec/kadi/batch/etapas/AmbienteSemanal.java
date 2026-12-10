package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.when;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Clima, lluvia y agua estancada por provincia y semana, desde 2020.
 *
 * <p>La lluvia sale de CHIRPS; si CHIRPS aún no publicó la semana, se usa la
 * precipitación de Open-Meteo y se indica en {@code lluvia_fuente}.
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
        return ctx.calendario()
                .filter(col("anio").geq(ANIO_INICIO))
                .select("anio", "semana", "idx")
                .crossJoin(ctx.poblacion().select("cod_provincia"))
                .join(ctx.clima(), claves, "left")
                .join(ctx.lluvia(), claves, "left")
                .join(ctx.agua(), claves, "left")
                .withColumn("lluvia_mm", coalesce(col("lluvia_chirps_mm"), col("precip_openmeteo_mm")))
                .withColumn("lluvia_fuente",
                        when(col("lluvia_chirps_mm").isNotNull(), lit("chirps"))
                                .when(col("precip_openmeteo_mm").isNotNull(), lit("openmeteo")))
                // sin clima la semana todavía no terminó o no se descargó
                .filter(col("temp_media_c").isNotNull());
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        exigir(datos.filter(col("lluvia_mm").lt(0)).isEmpty(), "hay lluvia negativa");
        exigir(datos.filter(col("humedad_media_pct").gt(100)).isEmpty(), "hay humedad mayor a 100 %");
        System.out.println("[kadi-batch] fuente de la lluvia por semana:");
        datos.groupBy("lluvia_fuente").count().show(false);
    }
}
