package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.count;
import static org.apache.spark.sql.functions.first;
import static org.apache.spark.sql.functions.lag;
import static org.apache.spark.sql.functions.last;
import static org.apache.spark.sql.functions.least;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.max;
import static org.apache.spark.sql.functions.percentile_approx;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.row_number;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.when;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.expressions.Window;
import org.apache.spark.sql.expressions.WindowSpec;

/**
 * Casos semanales de dengue y leptospirosis a partir de las gacetas del MSP.
 *
 * <p>Cada gaceta trae el acumulado del año por provincia. El proceso:
 * <ol>
 *   <li>se descartan las gacetas cuyo total no encaja con las vecinas del año (ver
 *       {@link #sinGacetasIncoherentes});</li>
 *   <li>si hay varias gacetas para la misma semana, se queda con una: primero las de
 *       conteos sobre las de tasas, luego la de fecha de corte más reciente y luego la de
 *       mayor acumulado;</li>
 *   <li>las tasas por 100 mil habitantes (dengue en 2025 e inicio de 2026) se convierten a
 *       casos con la población y el año se marca como estimado;</li>
 *   <li>una provincia ausente en una gaceta que sí existe tiene acumulado 0 (las tablas
 *       solo listan provincias con casos);</li>
 *   <li>un valor de una provincia que contradice al resto de su año se trata como semana sin
 *       dato (ver {@link #sinValoresErrados});</li>
 *   <li>el acumulado no puede bajar dentro del año: si el MSP revisa a la baja, se conserva
 *       el máximo anterior y la semana se marca como revisión;</li>
 *   <li>las semanas sin gaceta se interpolan linealmente entre acumulados conocidos (la
 *       semana 0 vale 0); las semanas posteriores a la última gaceta del año quedan vacías;</li>
 *   <li>casos de la semana = acumulado de la semana − acumulado de la anterior.</li>
 * </ol>
 */
public final class CasosMsp implements FuenteSemanal {

    private static final int ANIO_INICIO = 2020;

    /**
     * Razón entre el total de casos que declara el MSP en el texto de la gaceta y el que resulta
     * de aplicar sus tasas a la población de 2020. Es estable dentro de cada año (por ejemplo, 25 889
     * frente a 24 408 en la SE 23 y 37 840 frente a 35 668 en la SE 53 de 2025): el MSP usa la
     * población del año. Sin este ajuste, el paso de tasas a conteos en la SE 31 de 2026 se vería
     * como un salto de unos 2 000 casos en una semana.
     */
    private static final double AJUSTE_2025 = 1.061;
    private static final double AJUSTE_2026 = 1.072;

    /** Acumulado mínimo para juzgar una caída: con pocos casos, una revisión normal parece grande. */
    private static final int MINIMO_CAIDA = 10;

    @Override
    public String nombre() {
        return "casos";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        Dataset<Row> crudo = ctx.csv("msp/casos_por_gaceta.csv").select(
                col("enfermedad"),
                col("anio").cast("int").as("anio"),
                col("semana").cast("int").as("semana"),
                col("cod_provincia"),
                col("valor").cast("double").as("valor"),
                col("tipo_valor"),
                col("archivo"),
                col("fecha_corte"))
                // tasas por 100 mil habitantes convertidas a casos
                .join(ctx.poblacion().select("cod_provincia", "poblacion"), "cod_provincia")
                .withColumn("acum_gaceta", when(col("tipo_valor").equalTo("tasa_100k"),
                        col("valor").multiply(col("poblacion")).multiply(ajustePoblacion()).divide(100_000))
                        .otherwise(col("valor")));

        Dataset<Row> elegidas = elegirGaceta(sinGacetasIncoherentes(crudo));

        // valores de la gaceta elegida
        Dataset<Row> valores = crudo
                .join(elegidas.select("enfermedad", "anio", "semana", "archivo"),
                        new String[] {"enfermedad", "anio", "semana", "archivo"})
                .groupBy("enfermedad", "anio", "semana", "cod_provincia")
                .agg(max("acum_gaceta").as("acum_gaceta"));

        Dataset<Row> malla = malla(ctx, elegidas)
                .join(elegidas.select(col("enfermedad"), col("anio"), col("semana"),
                                col("archivo").as("gaceta"), col("tipo_valor")),
                        new String[] {"enfermedad", "anio", "semana"}, "left")
                .join(valores, new String[] {"enfermedad", "anio", "semana", "cod_provincia"}, "left")
                .withColumn("acum_obs", when(col("gaceta").isNotNull(), coalesce(col("acum_gaceta"), lit(0.0))));

        WindowSpec anio = Window.partitionBy("enfermedad", "cod_provincia", "anio").orderBy("semana");
        WindowSpec hastaAqui = anio.rowsBetween(Window.unboundedPreceding(), Window.currentRow());
        WindowSpec desdeAqui = anio.rowsBetween(Window.currentRow(), Window.unboundedFollowing());

        Dataset<Row> conocidos = sinValoresErrados(malla)
                .withColumn("max_acum", max("acum_obs").over(hastaAqui))
                .withColumn("conocido", when(col("acum_obs").isNotNull(), col("max_acum")))
                .withColumn("revision", coalesce(
                        col("acum_obs").lt(lag("max_acum", 1).over(anio)), lit(false)));

        Column prevValor = coalesce(last(col("conocido"), true).over(hastaAqui), lit(0.0));
        Column prevSemana = coalesce(last(when(col("conocido").isNotNull(), col("semana")), true).over(hastaAqui), lit(0));
        Column sigValor = first(col("conocido"), true).over(desdeAqui);
        Column sigSemana = first(when(col("conocido").isNotNull(), col("semana")), true).over(desdeAqui);

        Dataset<Row> acumulado = conocidos
                .withColumn("p_valor", prevValor)
                .withColumn("p_semana", prevSemana)
                .withColumn("s_valor", sigValor)
                .withColumn("s_semana", sigSemana)
                .withColumn("acumulado",
                        when(col("conocido").isNotNull(), col("conocido"))
                                .when(col("s_valor").isNotNull(), col("p_valor").plus(
                                        col("s_valor").minus(col("p_valor"))
                                                .multiply(col("semana").minus(col("p_semana")))
                                                .divide(col("s_semana").minus(col("p_semana"))))));

        Column anterior = when(col("semana").equalTo(1), lit(0.0)).otherwise(lag("acumulado", 1).over(anio));
        Column anioEstimado = max(when(col("tipo_valor").equalTo("tasa_100k"), 1).otherwise(0))
                .over(Window.partitionBy("enfermedad", "cod_provincia", "anio"));

        return acumulado
                .withColumn("casos", round(col("acumulado").minus(anterior), 2))
                .withColumn("acumulado", round(col("acumulado"), 2))
                .withColumn("interpolado", col("acum_obs").isNull().and(col("acumulado").isNotNull()))
                .withColumn("estimado", anioEstimado.equalTo(1))
                .select("enfermedad", "cod_provincia", "anio", "semana", "idx",
                        "acumulado", "casos", "interpolado", "estimado", "revision", "gaceta");
    }

    /**
     * Descarta gacetas cuyo total nacional no encaja con las vecinas del mismo año. El
     * acumulado anual solo crece, así que una gaceta es incoherente si:
     * <ul>
     *   <li>supera en más de un 10 % a la mediana de las tres siguientes (por ejemplo, la
     *       "SE 01" publicada en la página de 2025 que en realidad trae el cierre de 2024), o</li>
     *   <li>queda más de un 10 % por debajo de la mediana de las tres anteriores (tablas
     *       leídas a medias o que solo listan algunas provincias).</li>
     * </ul>
     * Las semanas descartadas se tratan como semanas sin gaceta y se interpolan. Si a una
     * gaceta le falta una provincia, su total se completa con el menor de los valores vecinos de
     * esa provincia: sin eso, una fila sin leer (Guayas en 2025) hacía descartar gacetas buenas.
     */
    private static Dataset<Row> sinGacetasIncoherentes(Dataset<Row> crudo) {
        WindowSpec provincia = Window.partitionBy("enfermedad", "anio", "cod_provincia").orderBy("semana", "archivo");
        Column previo = last(col("acum_gaceta"), true).over(
                provincia.rowsBetween(Window.unboundedPreceding(), -1));
        Column siguiente = first(col("acum_gaceta"), true).over(
                provincia.rowsBetween(1, Window.unboundedFollowing()));
        Dataset<Row> totales = crudo.select("enfermedad", "anio", "semana", "archivo").distinct()
                .crossJoin(crudo.select("cod_provincia").distinct())
                .join(crudo.select("enfermedad", "anio", "semana", "archivo", "cod_provincia", "acum_gaceta"),
                        new String[] {"enfermedad", "anio", "semana", "archivo", "cod_provincia"}, "left")
                .withColumn("previo", previo)
                .withColumn("siguiente", siguiente)
                .withColumn("completo", coalesce(col("acum_gaceta"),
                        when(col("previo").isNotNull().and(col("siguiente").isNotNull()),
                                least(col("previo"), col("siguiente"))),
                        lit(0.0)))
                .groupBy("enfermedad", "anio", "semana", "archivo")
                .agg(sum("completo").as("total"));
        WindowSpec orden = Window.partitionBy("enfermedad", "anio").orderBy("semana", "total");

        Dataset<Row> sinAltas = totales
                .withColumn("mediana_sig", percentile_approx(col("total"), lit(0.5), lit(10_000))
                        .over(orden.rowsBetween(1, 3)))
                .filter(col("mediana_sig").isNull().or(col("total").leq(col("mediana_sig").multiply(1.1))));
        Dataset<Row> coherentes = sinAltas
                .withColumn("mediana_ant", percentile_approx(col("total"), lit(0.5), lit(10_000))
                        .over(orden.rowsBetween(-3, -1)))
                .filter(col("mediana_ant").isNull().or(col("total").geq(col("mediana_ant").multiply(0.9))))
                .select("enfermedad", "anio", "semana", "archivo");

        long descartadas = totales.count() - coherentes.count();
        System.out.println("[kadi-batch] gacetas descartadas por total incoherente: " + descartadas);
        return crudo.join(coherentes, new String[] {"enfermedad", "anio", "semana", "archivo"});
    }

    /**
     * Borra los valores de una provincia que son errores de la gaceta y no revisiones, para que
     * se interpolen:
     * <ul>
     *   <li><b>picos:</b> el acumulado supera por mucho al último del año (dengue en Carchi en
     *       2023: 43 casos y después 1);</li>
     *   <li><b>caídas pasajeras:</b> el acumulado baja a menos del 60 % y luego se recupera
     *       (dengue en Galápagos en 2026: unos 300 casos, 1 caso en las SE 29 a 31 y 491 en la
     *       32). Sin esto quedarían varias semanas en cero y un salto falso al final.</li>
     * </ul>
     */
    private static Dataset<Row> sinValoresErrados(Dataset<Row> malla) {
        WindowSpec anio = Window.partitionBy("enfermedad", "cod_provincia", "anio").orderBy("semana");
        Dataset<Row> sinPicos = malla
                .withColumn("ultimo", last(col("acum_obs"), true).over(
                        anio.rowsBetween(Window.unboundedPreceding(), Window.unboundedFollowing())))
                .withColumn("acum_obs", when(
                        col("acum_obs").leq(col("ultimo").multiply(1.5).plus(5)), col("acum_obs")));
        Column antes = coalesce(
                max("acum_obs").over(anio.rowsBetween(Window.unboundedPreceding(), -1)), lit(0.0));
        Column despues = coalesce(
                max("acum_obs").over(anio.rowsBetween(1, Window.unboundedFollowing())), lit(0.0));
        Dataset<Row> limpia = sinPicos
                .withColumn("antes", antes)
                .withColumn("despues", despues)
                .withColumn("caida", col("antes").geq(MINIMO_CAIDA)
                        .and(col("acum_obs").lt(col("antes").multiply(0.6)))
                        .and(col("despues").geq(col("antes"))))
                .withColumn("acum_obs", when(coalesce(col("caida"), lit(false)), lit(null))
                        .otherwise(col("acum_obs")));
        return limpia.drop("ultimo", "antes", "despues", "caida");
    }

    private static Column ajustePoblacion() {
        return when(col("anio").equalTo(2025), AJUSTE_2025)
                .when(col("anio").geq(2026), AJUSTE_2026)
                .otherwise(1.0);
    }

    /** Una gaceta por enfermedad, año y semana. */
    private static Dataset<Row> elegirGaceta(Dataset<Row> crudo) {
        Dataset<Row> porArchivo = crudo
                .groupBy("enfermedad", "anio", "semana", "archivo", "tipo_valor")
                .agg(max("fecha_corte").as("fecha_corte"), sum("acum_gaceta").as("suma"), count("*").as("provincias"));
        WindowSpec orden = Window.partitionBy("enfermedad", "anio", "semana").orderBy(
                when(col("tipo_valor").equalTo("casos"), 0).otherwise(1),
                col("fecha_corte").desc_nulls_last(),
                col("suma").desc(),
                col("archivo").desc());
        return porArchivo
                .withColumn("orden", row_number().over(orden))
                .filter(col("orden").equalTo(1))
                .drop("orden");
    }

    /**
     * Todas las combinaciones enfermedad × provincia × semana desde 2020 hasta la última
     * semana con gaceta de cada enfermedad.
     */
    private static Dataset<Row> malla(Contexto ctx, Dataset<Row> elegidas) {
        Dataset<Row> calendario = ctx.calendario().filter(col("anio").geq(ANIO_INICIO));
        Dataset<Row> ultima = elegidas
                .join(calendario, new String[] {"anio", "semana"})
                .groupBy("enfermedad")
                .agg(max("idx").as("ultima_idx"));
        return ultima
                .crossJoin(calendario.select("anio", "semana", "idx"))
                .filter(col("idx").leq(col("ultima_idx")))
                .crossJoin(ctx.poblacion().select("cod_provincia"))
                .drop("ultima_idx");
    }
}
