package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.max;
import static org.apache.spark.sql.functions.round;

import ec.kadi.batch.Contexto;
import ec.kadi.batch.Csv;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Porcentaje del área provincial con agua estancada detectada por Sentinel-1.
 *
 * <p>El radar no pasa por toda la provincia cada semana; {@code cobertura_pct} indica qué
 * parte quedó cubierta. Las semanas con poca cobertura se completan en la etapa de
 * variables con el último valor confiable.
 */
public final class AguaSentinel1 implements FuenteSemanal {

    static final String ARCHIVO = "sentinel1/agua_semanal.csv";

    @Override
    public String nombre() {
        return "sentinel1";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        if (!ctx.existeRaw(ARCHIVO)) {
            System.out.println("[kadi-batch] sin " + ARCHIVO + ": agua estancada vacía");
            return Csv.vacio(ctx.spark(), new StructType()
                    .add("cod_provincia", DataTypes.StringType)
                    .add("anio", DataTypes.IntegerType)
                    .add("semana", DataTypes.IntegerType)
                    .add("agua_pct", DataTypes.DoubleType)
                    .add("cobertura_pct", DataTypes.DoubleType)
                    .add("imagenes", DataTypes.IntegerType));
        }
        return ctx.csv(ARCHIVO)
                .select(
                        col("cod_provincia"),
                        col("anio").cast("int").as("anio"),
                        col("semana").cast("int").as("semana"),
                        col("agua_pct").cast("double").as("agua_pct"),
                        col("cobertura_pct").cast("double").as("cobertura_pct"),
                        col("imagenes").cast("int").as("imagenes"))
                .groupBy("cod_provincia", "anio", "semana")
                .agg(
                        round(avg("agua_pct"), 4).as("agua_pct"),
                        round(max("cobertura_pct"), 1).as("cobertura_pct"),
                        max("imagenes").as("imagenes"));
    }
}
