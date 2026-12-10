package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.count;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.when;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/** Casos semanales por enfermedad, provincia y semana epidemiológica. */
public final class CasosSemanales extends Etapa {

    public CasosSemanales(Contexto ctx) {
        super(ctx);
    }

    @Override
    public String nombre() {
        return "casos_semanales";
    }

    @Override
    protected Dataset<Row> construir() {
        return ctx.casos();
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        exigir(datos.filter(col("casos").lt(0)).isEmpty(), "hay casos semanales negativos");
        exigir(datos.filter(col("cod_provincia").isNull()).isEmpty(), "hay filas sin provincia");

        System.out.println("[kadi-batch] casos por enfermedad y año:");
        datos.groupBy("enfermedad", "anio")
                .agg(
                        round(sum("casos"), 0).as("casos"),
                        count(when(col("interpolado"), 1)).as("semanas_interpoladas"),
                        count(when(col("revision"), 1)).as("revisiones_msp"),
                        count(when(col("casos").isNull(), 1)).as("semanas_sin_dato"))
                .orderBy("enfermedad", "anio")
                .show(20, false);
    }
}
