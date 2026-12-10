package ec.kadi.producers;

import static org.apache.spark.sql.functions.col;

import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Casos semanales por provincia y enfermedad hacia {@code casos-reportados}. */
public final class ReplayerCasos extends Replayer {

    @Override
    public String topico() {
        return "casos-reportados";
    }

    @Override
    protected String tabla() {
        return "casos_semanales";
    }

    @Override
    protected Dataset<Row> filtrar(Dataset<Row> tabla) {
        return tabla.filter(col("casos").isNotNull());
    }

    @Override
    protected Column[] campos() {
        return new Column[] {
                col("provincia"), col("cod_prov"), col("anio"), col("semana_epi"), col("enfermedad"),
                col("casos"), col("interpolado"), col("estimado"), col("gaceta").as("fuente")};
    }
}
