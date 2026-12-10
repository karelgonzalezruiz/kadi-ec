package ec.kadi.producers;

import static org.apache.spark.sql.functions.col;

import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Porcentaje de agua estancada detectada por Sentinel-1 hacia {@code satelite-agua}. */
public final class ReplayerAgua extends Replayer {

    @Override
    public String topico() {
        return "satelite-agua";
    }

    @Override
    protected String tabla() {
        return "ambiente_semanal";
    }

    @Override
    protected Dataset<Row> filtrar(Dataset<Row> tabla) {
        return tabla.filter(col("agua_pct").isNotNull());
    }

    @Override
    protected Column[] campos() {
        return new Column[] {
                col("provincia"), col("cod_prov"), col("anio"), col("semana_epi"),
                col("agua_pct"), col("cobertura_pct"), col("imagenes")};
    }
}
