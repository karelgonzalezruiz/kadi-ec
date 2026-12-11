package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.avg;
import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.cos;
import static org.apache.spark.sql.functions.count;
import static org.apache.spark.sql.functions.last;
import static org.apache.spark.sql.functions.lag;
import static org.apache.spark.sql.functions.lead;
import static org.apache.spark.sql.functions.least;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.max;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.sin;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.when;

import ec.kadi.batch.Contexto;
import ec.kadi.batch.fuentes.Poblacion;
import ec.kadi.common.Brotes;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.expressions.Window;
import org.apache.spark.sql.expressions.WindowSpec;

/**
 * Tabla de variables del modelo: una fila por enfermedad, provincia y semana.
 *
 * <p>Todas las variables de una fila usan solo información disponible al cierre de esa
 * semana (la semana actual y las anteriores). Las etiquetas {@code brote_h2},
 * {@code brote_h3} y {@code brote_h4} dicen si habrá brote 2, 3 o 4 semanas después.
 */
public final class Variables extends Etapa {

    /** Cobertura mínima de Sentinel-1 para confiar en el porcentaje de agua de la semana. */
    static final double COBERTURA_MINIMA = 50.0;

    static final int[] HORIZONTES = {2, 3, 4};

    private static final double SEMANAS_POR_ANIO = 52.1775;
    /** Tope de semanas_desde_brote: un año o más sin brote cuenta igual. */
    private static final int TOPE_SEMANAS_SIN_BROTE = 52;

    public Variables(Contexto ctx) {
        super(ctx);
    }

    @Override
    public String nombre() {
        return "features";
    }

    @Override
    protected Dataset<Row> construir() {
        String[] claveSemana = {"cod_provincia", "anio", "semana"};
        Dataset<Row> ambiente = ctx.obtener("ambiente_semanal")
                .select("cod_provincia", "anio", "semana", "temp_media_c", "humedad_media_pct",
                        "lluvia_mm", "lluvia_fuente", "agua_pct", "cobertura_pct");
        Dataset<Row> canal = ctx.obtener("canal_endemico")
                .select("enfermedad", "cod_provincia", "semana", "media", "umbral");

        Dataset<Row> base = ctx.obtener("casos_semanales")
                .join(ctx.poblacion().select("cod_provincia", "poblacion", "densidad_hab_km2", "region"),
                        "cod_provincia")
                .withColumn("tasa_100k", round(col("casos").divide(col("poblacion")).multiply(100_000), 4))
                .join(ambiente, claveSemana, "left")
                .join(canal, new String[] {"enfermedad", "cod_provincia", "semana"}, "left");

        WindowSpec w = Window.partitionBy("enfermedad", "cod_provincia").orderBy("idx");
        WindowSpec hastaAqui = w.rowsBetween(Window.unboundedPreceding(), Window.currentRow());
        WindowSpec cuatroPrevias = w.rowsBetween(-4, -1);
        WindowSpec dosPrevias = w.rowsBetween(-2, -1);

        Dataset<Row> df = base
                // agua estancada: solo semanas con buena cobertura; si no, el último valor confiable
                .withColumn("agua_confiable", when(col("cobertura_pct").geq(COBERTURA_MINIMA), col("agua_pct")))
                .withColumn("agua_estancada_pct", last(col("agua_confiable"), true).over(hastaAqui))
                .withColumn("agua_imputada", col("agua_confiable").isNull().and(col("agua_estancada_pct").isNotNull()))
                .drop("agua_confiable", "agua_pct")
                .withColumn("brote", when(col("casos").isNull().or(col("umbral").isNull()), lit(null))
                        .when(col("casos").gt(col("umbral")).and(col("casos").geq(Brotes.MINIMO_CASOS)), lit(1))
                        .otherwise(lit(0)));

        for (int k = 1; k <= 4; k++) {
            df = df
                    .withColumn("casos_lag" + k, lag("casos", k).over(w))
                    .withColumn("tasa_lag" + k, lag("tasa_100k", k).over(w))
                    .withColumn("lluvia_lag" + k, lag("lluvia_mm", k).over(w));
        }

        df = df
                .withColumn("lluvia_acum_2s", round(sum("lluvia_mm").over(dosPrevias), 2))
                .withColumn("lluvia_acum_4s", round(sum("lluvia_mm").over(cuatroPrevias), 2))
                .withColumn("temp_lag1", lag("temp_media_c", 1).over(w))
                .withColumn("humedad_lag1", lag("humedad_media_pct", 1).over(w))
                .withColumn("temp_media_4s", round(avg("temp_media_c").over(cuatroPrevias), 2))
                .withColumn("humedad_media_4s", round(avg("humedad_media_pct").over(cuatroPrevias), 2))
                .withColumn("agua_lag1", lag("agua_estancada_pct", 1).over(w))
                .withColumn("agua_lag2", lag("agua_estancada_pct", 2).over(w))
                .withColumn("agua_max_4s", max("agua_estancada_pct").over(cuatroPrevias))
                .withColumn("casos_acum_4s", round(sum("casos").over(cuatroPrevias), 2))
                // historia de brotes de la provincia: la semana pasada y cuánto hace del último
                .withColumn("brote_lag1", lag("brote", 1).over(w))
                .withColumn("razon_umbral_lag1",
                        round(lag("casos", 1).over(w).divide(lag("umbral", 1).over(w).plus(1)), 4))
                .withColumn("ultimo_brote_idx",
                        last(when(col("brote").equalTo(1), col("idx")), true).over(w.rowsBetween(Window.unboundedPreceding(), -1)))
                .withColumn("semanas_desde_brote", coalesce(
                        least(col("idx").minus(col("ultimo_brote_idx")), lit(TOPE_SEMANAS_SIN_BROTE)), lit(TOPE_SEMANAS_SIN_BROTE)))
                .drop("ultimo_brote_idx");

        df = conAnomaliaDeLluvia(df);
        df = conRezagoEspacial(df, w);

        Column angulo = col("semana").multiply(2 * Math.PI / SEMANAS_POR_ANIO);
        df = df
                .withColumn("sin_semana", round(sin(angulo), 6))
                .withColumn("cos_semana", round(cos(angulo), 6))
                .withColumn("conjunto", when(col("anio").leq(ctx.entrenamientoHasta()), lit("entrenamiento"))
                        .otherwise(lit("prueba")));

        for (int h : HORIZONTES) {
            df = df.withColumn("brote_h" + h, lead("brote", h).over(w));
        }
        return df;
    }

    /** Diferencia entre la lluvia de la semana y su promedio histórico (años de entrenamiento). */
    private Dataset<Row> conAnomaliaDeLluvia(Dataset<Row> df) {
        Dataset<Row> historica = ctx.obtener("ambiente_semanal")
                .filter(col("anio").leq(ctx.entrenamientoHasta()))
                .groupBy("cod_provincia", "semana")
                .agg(avg("lluvia_mm").as("lluvia_media_historica"));
        return df.join(historica, new String[] {"cod_provincia", "semana"}, "left")
                .withColumn("lluvia_anomalia", round(col("lluvia_mm").minus(col("lluvia_media_historica")), 2))
                .drop("lluvia_media_historica");
    }

    /** Tasa promedio de las provincias vecinas en la semana anterior. */
    private Dataset<Row> conRezagoEspacial(Dataset<Row> df, WindowSpec w) {
        Dataset<Row> tasasVecinas = df.select(
                col("enfermedad"), col("cod_provincia").as("cod_vecino"), col("idx"), col("tasa_100k"));
        Dataset<Row> vecinos = Poblacion.vecinos(ctx)
                .join(tasasVecinas, "cod_vecino")
                .groupBy("enfermedad", "cod_provincia", "idx")
                .agg(avg("tasa_100k").as("vecinos_tasa"));
        return df.join(vecinos, new String[] {"enfermedad", "cod_provincia", "idx"}, "left")
                .withColumn("vecinos_tasa_lag1", round(coalesce(lag("vecinos_tasa", 1).over(w), lit(0.0)), 4))
                .drop("vecinos_tasa");
    }

    @Override
    protected void validar(Dataset<Row> datos) {
        long duplicadas = datos.groupBy("enfermedad", "cod_provincia", "anio", "semana").count()
                .filter(col("count").gt(1)).count();
        exigir(duplicadas == 0, duplicadas + " filas duplicadas por enfermedad, provincia y semana");

        System.out.println("[kadi-batch] semanas de brote por enfermedad y conjunto:");
        datos.groupBy("enfermedad", "conjunto")
                .agg(
                        count("*").as("filas"),
                        sum("brote").as("semanas_brote"),
                        round(avg("brote").multiply(100), 2).as("pct_brote"),
                        count(when(col("brote_h3").isNotNull(), 1)).as("filas_con_etiqueta_h3"))
                .orderBy("enfermedad", "conjunto")
                .show(false);
    }
}
