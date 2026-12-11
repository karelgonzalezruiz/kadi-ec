package ec.kadi.streaming;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.from_json;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.struct;
import static org.apache.spark.sql.functions.to_json;
import static org.apache.spark.sql.functions.when;

import ec.kadi.common.Brotes;
import ec.kadi.common.Provincias;
import ec.kadi.ml.Datos;
import ec.kadi.ml.Entrenamiento;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.apache.spark.api.java.function.VoidFunction2;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Procesa cada micro-lote del streaming (foreachBatch).
 *
 * <ol>
 *   <li>Guarda el clima y el agua estancada que llegan, por provincia y semana.</li>
 *   <li>Por cada semana con casos nuevos, toma la fila de esa semana en
 *       {@code /processed/features} (rezagos, canal endémico, densidad) y reemplaza los
 *       valores de la semana actual por los que llegaron por Kafka: casos, temperatura,
 *       humedad, lluvia y agua.</li>
 *   <li>Aplica el modelo de cada enfermedad y horizonte (el mismo pipeline del
 *       entrenamiento) y calcula el nivel de riesgo con su umbral.</li>
 *   <li>Ordena las provincias de la semana por probabilidad y publica las alertas en
 *       {@code alertas-riesgo}, con la provincia como clave.</li>
 * </ol>
 *
 * <p>Los mensajes ilegibles, con valores imposibles o de una semana que todavía no pasó por el
 * batch (sin rezagos no se puede predecir) van a {@code ingesta-errores} (dead letter queue) con
 * el motivo, para revisarlos sin perderlos.
 */
final class ProcesadorLote implements VoidFunction2<Dataset<Row>, Long> {

    static final String TOPICO_ALERTAS = "alertas-riesgo";

    private static final StructType ESQ_CASOS = new StructType()
            .add("cod_prov", DataTypes.StringType)
            .add("anio", DataTypes.IntegerType)
            .add("semana_epi", DataTypes.IntegerType)
            .add("enfermedad", DataTypes.StringType)
            .add("casos", DataTypes.DoubleType);

    private static final StructType ESQ_CLIMA = new StructType()
            .add("cod_prov", DataTypes.StringType)
            .add("anio", DataTypes.IntegerType)
            .add("semana_epi", DataTypes.IntegerType)
            .add("temp_media_c", DataTypes.DoubleType)
            .add("humedad_media_pct", DataTypes.DoubleType)
            .add("lluvia_mm", DataTypes.DoubleType);

    private static final StructType ESQ_AGUA = new StructType()
            .add("cod_prov", DataTypes.StringType)
            .add("anio", DataTypes.IntegerType)
            .add("semana_epi", DataTypes.IntegerType)
            .add("agua_pct", DataTypes.DoubleType)
            .add("cobertura_pct", DataTypes.DoubleType);

    private static final StructType ESQ_SEMANA = new StructType()
            .add("enfermedad", DataTypes.StringType)
            .add("cod_provincia", DataTypes.StringType)
            .add("anio", DataTypes.IntegerType)
            .add("semana", DataTypes.IntegerType)
            .add("casos_k", DataTypes.DoubleType)
            .add("temp_k", DataTypes.DoubleType)
            .add("humedad_k", DataTypes.DoubleType)
            .add("lluvia_k", DataTypes.DoubleType)
            .add("agua_k", DataTypes.DoubleType);

    private static final StructType ESQ_ALERTA = new StructType()
            .add("provincia", DataTypes.StringType)
            .add("cod_prov", DataTypes.StringType)
            .add("anio", DataTypes.IntegerType)
            .add("semana_epi", DataTypes.IntegerType)
            .add("enfermedad", DataTypes.StringType)
            .add("horizonte_semanas", DataTypes.IntegerType)
            .add("probabilidad", DataTypes.DoubleType)
            .add("nivel", DataTypes.StringType)
            .add("ranking", DataTypes.IntegerType)
            .add("factores", DataTypes.createArrayType(DataTypes.StringType))
            .add("casos_semana", DataTypes.DoubleType)
            .add("modelo", DataTypes.StringType)
            .add("umbral", DataTypes.DoubleType)
            .add("generado", DataTypes.StringType);

    /** Cobertura mínima de Sentinel-1 para usar el agua de la semana (igual que en batch). */
    private static final double COBERTURA_MINIMA = 50.0;

    private final transient Dataset<Row> features;
    private final transient List<ModeloCargado> modelos;
    private final String bootstrap;

    private final Map<String, double[]> clima = new HashMap<>();
    private final Map<String, Double> agua = new HashMap<>();
    private final Map<String, Map<String, Double>> probabilidadesPorSemana = new HashMap<>();

    ProcesadorLote(Dataset<Row> features, List<ModeloCargado> modelos, String bootstrap) {
        this.features = features;
        this.modelos = modelos;
        this.bootstrap = bootstrap;
    }

    private static final StructType ESQ_ERROR = new StructType()
            .add("topico", DataTypes.StringType)
            .add("mensaje", DataTypes.StringType)
            .add("motivo", DataTypes.StringType)
            .add("origen", DataTypes.StringType)
            .add("lote", DataTypes.LongType)
            .add("detectado", DataTypes.StringType);

    @Override
    public void call(Dataset<Row> lote, Long id) {
        Dataset<Row> mensajes = lote.selectExpr("topic", "CAST(value AS STRING) AS json").cache();
        List<Row> errores = new ArrayList<>();
        try {
            procesar(lote.sparkSession(), mensajes, id, errores);
        } finally {
            mensajes.unpersist();
        }
        publicarErrores(lote.sparkSession(), errores, id);
    }

    private void publicarErrores(SparkSession spark, List<Row> errores, long id) {
        if (errores.isEmpty()) {
            return;
        }
        String detectado = Instant.now().toString();
        List<Row> filas = new ArrayList<>();
        for (Row e : errores) {
            filas.add(RowFactory.create(e.getString(0), e.getString(1), e.getString(2), "kadi-streaming", id, detectado));
        }
        spark.createDataFrame(filas, ESQ_ERROR)
                .select(col("topico").as("key"), to_json(struct(col("*"))).as("value"))
                .write()
                .format("kafka")
                .option("kafka.bootstrap.servers", bootstrap)
                .option("topic", Validacion.TOPICO_ERRORES)
                .save();
        System.out.printf("[kadi-streaming] lote %d: %d mensajes rechazados enviados a %s%n",
                id, errores.size(), Validacion.TOPICO_ERRORES);
    }

    private void procesar(SparkSession spark, Dataset<Row> mensajes, long id, List<Row> errores) {
        for (Row r : leer(mensajes, "clima", ESQ_CLIMA, errores)) {
            clima.put(clave(r.getString(0), r.getInt(1), r.getInt(2)),
                    new double[] {valor(r, 3), valor(r, 4), valor(r, 5)});
        }
        for (Row r : leer(mensajes, "satelite-agua", ESQ_AGUA, errores)) {
            if (!r.isNullAt(4) && r.getDouble(4) >= COBERTURA_MINIMA && !r.isNullAt(3)) {
                agua.put(clave(r.getString(0), r.getInt(1), r.getInt(2)), r.getDouble(3));
            }
        }
        List<Row> casos = leer(mensajes, "casos-reportados", ESQ_CASOS, errores);
        if (casos.isEmpty()) {
            return;
        }

        List<Row> semana = new ArrayList<>();
        TreeSet<String> etiquetas = new TreeSet<>();
        for (Row r : casos) {
            String k = clave(r.getString(0), r.getInt(1), r.getInt(2));
            double[] c = clima.get(k);
            semana.add(RowFactory.create(r.getString(3), r.getString(0), r.getInt(1), r.getInt(2),
                    r.isNullAt(4) ? null : r.getDouble(4),
                    c == null ? null : nulo(c[0]), c == null ? null : nulo(c[1]), c == null ? null : nulo(c[2]),
                    agua.get(k)));
            etiquetas.add(String.format("%d-SE%02d", r.getInt(1), r.getInt(2)));
        }
        Dataset<Row> llegadas = spark.createDataFrame(semana, ESQ_SEMANA);
        String[] claves = {"enfermedad", "cod_provincia", "anio", "semana"};
        for (String json : llegadas.join(features, claves, "left_anti")
                .select(col("cod_provincia").as("cod_prov"), col("anio"), col("semana").as("semana_epi"),
                        col("enfermedad"), col("casos_k").as("casos"))
                .toJSON().collectAsList()) {
            errores.add(RowFactory.create("casos-reportados", json, Validacion.SIN_HISTORICO));
        }
        Dataset<Row> actual = conValoresDeKafka(features.join(llegadas, claves)).cache();

        List<Row> alertas = new ArrayList<>();
        String generado = Instant.now().toString();
        for (ModeloCargado m : modelos) {
            Dataset<Row> datos = Datos.paraPrediccion(actual, m.enfermedad());
            List<Row> predicciones = Entrenamiento.puntuarPromedio(m.componentes(), datos)
                    .join(actual.filter(col("enfermedad").equalTo(m.enfermedad()))
                                    .select("cod_provincia", "anio", "semana", "casos"),
                            new String[] {"cod_provincia", "anio", "semana"})
                    .select("cod_provincia", "anio", "semana", "score", "casos")
                    .collectAsList();
            for (Row p : predicciones) {
                String cod = p.getString(0);
                int anio = p.getInt(1);
                int se = p.getInt(2);
                double prob = Math.round(m.calibracion().aplicar(p.getDouble(3)) * 10_000) / 10_000.0;
                Map<String, Double> deLaSemana = probabilidadesPorSemana.computeIfAbsent(
                        m.enfermedad() + "|" + m.horizonte() + "|" + anio + "|" + se, k -> new HashMap<>());
                deLaSemana.put(cod, prob);
                alertas.add(RowFactory.create(
                        Provincias.porCodigo(cod).map(x -> x.nombre()).orElse(cod), cod, anio, se,
                        m.enfermedad(), m.horizonte(), prob, m.nivel(prob), 0,
                        m.factores().toArray(new String[0]),
                        p.isNullAt(4) ? null : p.getDouble(4), m.nombre(), m.umbral(), generado));
            }
        }
        actual.unpersist();

        List<Row> conRanking = new ArrayList<>(alertas.size());
        for (Row a : alertas) {
            Map<String, Double> deLaSemana = probabilidadesPorSemana.get(
                    a.getString(4) + "|" + a.getInt(5) + "|" + a.getInt(2) + "|" + a.getInt(3));
            double prob = a.getDouble(6);
            int ranking = 1 + (int) deLaSemana.values().stream().filter(v -> v > prob).count();
            Object[] campos = new Object[a.length()];
            for (int i = 0; i < a.length(); i++) {
                campos[i] = a.get(i);
            }
            campos[8] = ranking;
            conRanking.add(RowFactory.create(campos));
        }

        Dataset<Row> salida = spark.createDataFrame(conRanking, ESQ_ALERTA);
        salida.select(col("cod_prov").as("key"), to_json(struct(col("*"))).as("value"))
                .write()
                .format("kafka")
                .option("kafka.bootstrap.servers", bootstrap)
                .option("topic", TOPICO_ALERTAS)
                .save();

        long altas = conRanking.stream().filter(a -> "alto".equals(a.getString(7))).count();
        System.out.printf("[kadi-streaming] lote %d: %s, %d casos recibidos, %d alertas publicadas (%d de riesgo alto)%n",
                id, String.join(", ", etiquetas), casos.size(), conRanking.size(), altas);
    }

    /**
     * Reemplaza los valores de la semana actual por los que llegaron por Kafka y recalcula
     * las variables que dependen de ellos. Los rezagos quedan como están en el histórico.
     */
    private static Dataset<Row> conValoresDeKafka(Dataset<Row> df) {
        return df
                // la anomalía conserva el promedio histórico: anomalía nueva = lluvia nueva − (lluvia − anomalía)
                .withColumn("lluvia_anomalia", coalesce(
                        round(col("lluvia_k").minus(col("lluvia_mm").minus(col("lluvia_anomalia"))), 2),
                        col("lluvia_anomalia")))
                .withColumn("casos", coalesce(col("casos_k"), col("casos")))
                .withColumn("temp_media_c", coalesce(col("temp_k"), col("temp_media_c")))
                .withColumn("humedad_media_pct", coalesce(col("humedad_k"), col("humedad_media_pct")))
                .withColumn("lluvia_mm", coalesce(col("lluvia_k"), col("lluvia_mm")))
                .withColumn("agua_estancada_pct", coalesce(col("agua_k"), col("agua_estancada_pct")))
                .withColumn("tasa_100k", round(col("casos").divide(col("poblacion")).multiply(100_000), 4))
                .withColumn("brote", when(col("umbral").isNull(), lit(null))
                        .when(col("casos").gt(col("umbral")).and(col("casos").geq(Brotes.MINIMO_CASOS)), lit(1))
                        .otherwise(lit(0)))
                .drop("casos_k", "temp_k", "humedad_k", "lluvia_k", "agua_k");
    }

    /** Mensajes válidos del tópico; los inválidos se agregan a {@code errores} (tópico, JSON, motivo). */
    private static List<Row> leer(Dataset<Row> mensajes, String topico, StructType esquema, List<Row> errores) {
        List<Row> validos = new ArrayList<>();
        for (Row r : mensajes.filter(col("topic").equalTo(topico))
                .select(col("json"), from_json(col("json"), esquema).as("m"))
                .collectAsList()) {
            Row m = r.isNullAt(1) ? null : r.getStruct(1);
            String motivo = Validacion.motivo(topico, campos(m));
            if (motivo == null) {
                validos.add(m);
            } else {
                errores.add(RowFactory.create(topico, r.getString(0), motivo));
            }
        }
        return validos;
    }

    /** Campos del mensaje por nombre; nulo si el JSON no se pudo leer. */
    private static Map<String, Object> campos(Row m) {
        if (m == null) {
            return null;
        }
        String[] nombres = m.schema().fieldNames();
        Map<String, Object> campos = new HashMap<>();
        boolean alguno = false;
        for (int i = 0; i < nombres.length; i++) {
            campos.put(nombres[i], m.get(i));
            alguno |= !m.isNullAt(i);
        }
        return alguno ? campos : null;
    }

    private static String clave(String cod, int anio, int semana) {
        return cod + "|" + anio + "|" + semana;
    }

    private static double valor(Row r, int i) {
        return r.isNullAt(i) ? Double.NaN : r.getDouble(i);
    }

    private static Double nulo(double v) {
        return Double.isNaN(v) ? null : v;
    }
}
