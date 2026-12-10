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
 * Compara el total anual de dengue calculado por KADI con OpenDengue (base global,
 * CC BY-SA), que se usa solo para validar. OpenDengue trae Ecuador hasta 2024.
 */
public final class Validacion extends Etapa {

    private static final String ARCHIVO = "opendengue/opendengue_ecuador.csv";

    public Validacion(Contexto ctx) {
        super(ctx);
    }

    @Override
    public String nombre() {
        return "validacion_opendengue";
    }

    @Override
    protected String[] particiones() {
        return SIN_PARTICION;
    }

    @Override
    protected Dataset<Row> construir() {
        Dataset<Row> kadi = ctx.obtener("casos_semanales")
                .filter(col("enfermedad").equalTo("dengue"))
                .groupBy("anio")
                .agg(round(sum("casos"), 0).as("casos_kadi"));

        if (!ctx.existeRaw(ARCHIVO)) {
            System.out.println("[kadi-batch] sin " + ARCHIVO + ": se omite la comparación");
            return kadi.withColumn("casos_opendengue", lit(null).cast("double"))
                    .withColumn("diferencia_pct", lit(null).cast("double"));
        }

        Dataset<Row> nacional = ctx.csv(ARCHIVO)
                .filter(col("S_res").equalTo("Admin0"))
                .select(
                        col("Year").cast("int").as("anio"),
                        col("T_res"),
                        col("dengue_total").cast("double").as("casos"))
                .groupBy("anio")
                .agg(
                        sum(when(col("T_res").equalTo("Year"), col("casos"))).as("anual"),
                        sum(when(col("T_res").equalTo("Week"), col("casos"))).as("semanal"))
                .select(col("anio"), coalesce(col("anual"), col("semanal")).as("casos_opendengue"));

        return kadi.join(nacional, new String[] {"anio"}, "left")
                .withColumn("diferencia_pct", round(col("casos_kadi").minus(col("casos_opendengue"))
                        .divide(col("casos_opendengue")).multiply(100), 2))
                .orderBy("anio");
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        System.out.println("[kadi-batch] dengue: total anual de KADI frente a OpenDengue:");
        datos.show(false);
    }
}
