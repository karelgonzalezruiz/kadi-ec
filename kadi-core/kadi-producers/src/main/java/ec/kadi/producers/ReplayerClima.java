package ec.kadi.producers;

import static org.apache.spark.sql.functions.col;

import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Temperatura, humedad y lluvia semanales por provincia hacia {@code clima}. */
public final class ReplayerClima extends Replayer {

    @Override
    public String topico() {
        return "clima";
    }

    @Override
    protected String tabla() {
        return "ambiente_semanal";
    }

    @Override
    protected Dataset<Row> filtrar(Dataset<Row> tabla) {
        return tabla.filter(col("temp_media_c").isNotNull());
    }

    @Override
    protected Column[] campos() {
        return new Column[] {
                col("provincia"), col("cod_prov"), col("anio"), col("semana_epi"),
                col("temp_media_c"), col("humedad_media_pct"), col("lluvia_mm"), col("lluvia_fuente")};
    }
}
