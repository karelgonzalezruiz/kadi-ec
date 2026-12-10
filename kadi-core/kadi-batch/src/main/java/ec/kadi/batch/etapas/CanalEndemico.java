package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.array;
import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.count;
import static org.apache.spark.sql.functions.explode;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.stddev_samp;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Canal endémico: umbral de brote por enfermedad, provincia y semana epidemiológica.
 *
 * <p>Umbral = media + 2 desviaciones estándar de los casos de la misma semana en la misma
 * provincia, calculado solo con los años de entrenamiento para no filtrar información del
 * periodo de prueba. Con cinco años hay pocos valores por semana, así que cada semana se
 * calcula con ella y sus dos vecinas (s−1, s, s+1), lo que da hasta 15 observaciones.
 */
public final class CanalEndemico extends Etapa {

    private static final int ANIO_INICIO = 2020;

    public CanalEndemico(Contexto ctx) {
        super(ctx);
    }

    @Override
    public String nombre() {
        return "canal_endemico";
    }

    @Override
    protected String[] particiones() {
        return SIN_PARTICION;
    }

    @Override
    protected Dataset<Row> construir() {
        return ctx.obtener("casos_semanales")
                .filter(col("anio").between(ANIO_INICIO, ctx.entrenamientoHasta()))
                .filter(col("casos").isNotNull())
                .withColumn("desfase", explode(array(lit(-1), lit(0), lit(1))))
                .withColumn("semana_canal", col("semana").plus(col("desfase")))
                .filter(col("semana_canal").between(1, 53))
                .groupBy(col("enfermedad"), col("cod_provincia"), col("semana_canal").as("semana"))
                .agg(
                        avg("casos").as("media"),
                        stddev_samp("casos").as("desviacion"),
                        count("casos").as("observaciones"))
                .withColumn("umbral", round(col("media").plus(coalesce(col("desviacion"), lit(0.0)).multiply(2)), 3))
                .withColumn("media", round(col("media"), 3))
                .withColumn("desviacion", round(col("desviacion"), 3));
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        exigir(datos.filter(col("umbral").lt(0)).isEmpty(), "umbral negativo");
    }
}
