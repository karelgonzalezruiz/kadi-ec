package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.round;

import ec.kadi.batch.Contexto;
import ec.kadi.batch.Csv;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Lluvia semanal de CHIRPS, promediada sobre la provincia. El histórico sale de Earth Engine y
 * las semanas que todavía no tiene, de UCSB.
 *
 * <p>Si el archivo todavía no existe, devuelve una tabla vacía y la lluvia se toma de
 * Open-Meteo.
 */
public final class LluviaChirps implements FuenteSemanal {

    static final String ARCHIVO = "chirps/lluvia_semanal.csv";
    static final String RECIENTE = "chirps/lluvia_reciente.csv";

    @Override
    public String nombre() {
        return "chirps";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        if (!ctx.existeRaw(ARCHIVO)) {
            System.out.println("[kadi-batch] sin " + ARCHIVO + ": la lluvia se toma de Open-Meteo");
            return Csv.vacio(ctx.spark(), new StructType()
                    .add("cod_provincia", DataTypes.StringType)
                    .add("anio", DataTypes.IntegerType)
                    .add("semana", DataTypes.IntegerType)
                    .add("lluvia_chirps_mm", DataTypes.DoubleType));
        }
        Dataset<Row> historico = semanal(ctx, ARCHIVO);
        if (!ctx.existeRaw(RECIENTE)) {
            return historico;
        }
        Dataset<Row> nuevas = semanal(ctx, RECIENTE).join(historico,
                new String[] {"cod_provincia", "anio", "semana"}, "left_anti");
        return historico.unionByName(nuevas);
    }

    private static Dataset<Row> semanal(Contexto ctx, String archivo) {
        return ctx.csv(archivo)
                .select(
                        col("cod_provincia"),
                        col("anio").cast("int").as("anio"),
                        col("semana").cast("int").as("semana"),
                        col("lluvia_mm").cast("double").as("lluvia_mm"))
                .groupBy("cod_provincia", "anio", "semana")
                .agg(round(avg("lluvia_mm"), 2).as("lluvia_chirps_mm"));
    }
}
