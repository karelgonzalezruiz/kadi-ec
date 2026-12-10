package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.count;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.to_date;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Clima diario de Open-Meteo (ERA5) agregado a semana epidemiológica. */
public final class ClimaOpenMeteo implements FuenteSemanal {

    @Override
    public String nombre() {
        return "clima";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        Dataset<Row> diario = ctx.csv("openmeteo/clima_diario.csv").select(
                col("cod_provincia"),
                to_date(col("fecha")).as("fecha"),
                col("temp_media_c").cast("double").as("temp"),
                col("humedad_media_pct").cast("double").as("humedad"),
                col("precipitacion_mm").cast("double").as("precip"));
        return diario
                .join(Calendario.dias(ctx.calendario()), "fecha")
                .groupBy("cod_provincia", "anio", "semana")
                .agg(
                        round(avg("temp"), 2).as("temp_media_c"),
                        round(avg("humedad"), 2).as("humedad_media_pct"),
                        round(sum("precip"), 2).as("precip_openmeteo_mm"),
                        count("fecha").as("dias_clima"));
    }
}
