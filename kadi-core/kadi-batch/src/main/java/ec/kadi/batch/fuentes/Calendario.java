package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.explode;
import static org.apache.spark.sql.functions.row_number;
import static org.apache.spark.sql.functions.sequence;
import static org.apache.spark.sql.functions.to_date;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.expressions.Window;

/**
 * Calendario de semanas epidemiológicas (domingo a sábado) generado en la ingesta.
 *
 * <p>Agrega {@code idx}, un número correlativo de semana que no se reinicia con el año,
 * para calcular rezagos que cruzan de diciembre a enero.
 */
public final class Calendario implements FuenteSemanal {

    @Override
    public String nombre() {
        return "calendario";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        return ctx.csv("calendario_semanas.csv")
                .select(
                        col("anio").cast("int").as("anio"),
                        col("semana").cast("int").as("semana"),
                        to_date(col("inicio")).as("inicio"),
                        to_date(col("fin")).as("fin"))
                .withColumn("idx", row_number().over(Window.orderBy("anio", "semana")));
    }

    /** Una fila por día con su año y semana epidemiológica, para agregar series diarias. */
    public static Dataset<Row> dias(Dataset<Row> calendario) {
        return calendario
                .withColumn("fecha", explode(sequence(col("inicio"), col("fin"))))
                .select("fecha", "anio", "semana");
    }
}
