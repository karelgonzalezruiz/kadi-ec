package ec.kadi.serving;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.explode;
import static org.apache.spark.sql.functions.lag;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.struct;
import static org.apache.spark.sql.functions.substring;
import static org.apache.spark.sql.functions.to_date;
import static org.apache.spark.sql.functions.to_json;

import ec.kadi.common.Provincia;
import org.apache.spark.sql.expressions.Window;
import ec.kadi.common.Provincias;
import ec.kadi.ml.Datos;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.SaveMode;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Capa de servicio de la arquitectura Lambda: copia a PostgreSQL/PostGIS las vistas batch
 * que consulta la API, desde HDFS.
 *
 * <pre>
 * spark-submit --class ec.kadi.serving.ServicioApp kadi-serving.jar
 *     [--raw hdfs://namenode:8020/raw] [--processed hdfs://namenode:8020/processed]
 *     [--models hdfs://namenode:8020/models]
 *     [--jdbc jdbc:postgresql://postgres:5432/kadi] [--usuario kadi] [--clave kadi]
 * </pre>
 *
 * Tablas: {@code provincia} (con la geometría simplificada en PostGIS), {@code semana_provincia},
 * {@code prediccion}, {@code metrica} y {@code modelo_elegido}. Cada carga vacía y vuelve a
 * llenar las tablas, así que se puede repetir después de cada corrida de batch o del modelo.
 */
public final class ServicioApp {

    /** Tolerancia de simplificación de los límites, en grados (unos 500 m). */
    private static final double TOLERANCIA_GRADOS = 0.005;

    private static final StructType ESQ_PROVINCIA = new StructType()
            .add("cod_provincia", DataTypes.StringType)
            .add("nombre", DataTypes.StringType)
            .add("region", DataTypes.StringType);

    private ServicioApp() {
    }

    public static void main(String[] args) throws SQLException {
        Map<String, String> o = leerOpciones(args);
        String raw = o.getOrDefault("raw", "hdfs://namenode:8020/raw");
        String processed = o.getOrDefault("processed", "hdfs://namenode:8020/processed");
        String models = o.getOrDefault("models", "hdfs://namenode:8020/models");
        String url = o.getOrDefault("jdbc", "jdbc:postgresql://postgres:5432/kadi");
        Properties conexion = new Properties();
        conexion.setProperty("user", o.getOrDefault("usuario", "kadi"));
        conexion.setProperty("password", o.getOrDefault("clave", "kadi"));
        conexion.setProperty("driver", "org.postgresql.Driver");

        SparkSession spark = SparkSession.builder().appName("kadi-serving").getOrCreate();
        spark.sparkContext().setLogLevel("WARN");

        try (Connection c = DriverManager.getConnection(url, conexion)) {
            ejecutarScript(c, leerRecurso("/esquema-servicio.sql"));
        }

        escribir(provincias(spark, raw), "provincia", url, conexion);
        try (Connection c = DriverManager.getConnection(url, conexion); Statement s = c.createStatement()) {
            int n = s.executeUpdate("UPDATE provincia SET geom = ST_Multi(ST_SimplifyPreserveTopology("
                    + "ST_SetSRID(ST_GeomFromGeoJSON(geojson), 4326), " + TOLERANCIA_GRADOS + "))");
            s.executeUpdate("UPDATE provincia SET geojson = ST_AsGeoJSON(geom, 4)");
            System.out.printf("[kadi-serving] geometrías simplificadas en PostGIS: %d provincias%n", n);
        }

        Dataset<Row> calendario = spark.read().option("header", true).csv(raw + "/calendario_semanas.csv")
                .select(col("anio").cast("int").as("anio"), col("semana").cast("int").as("semana"),
                        to_date(col("inicio")).as("inicio"), to_date(col("fin")).as("fin"));
        // los casos de una semana son el acumulado menos el de la semana anterior: si alguno de los
        // dos se interpoló (semana sin gaceta del MSP), la cifra de la semana es estimada
        Dataset<Row> estimadas = spark.read().parquet(processed + "/casos_semanales")
                .withColumn("previo_interpolado", lag(col("interpolado"), 1).over(
                        Window.partitionBy("enfermedad", "cod_provincia", "anio").orderBy("semana")))
                .select(col("enfermedad"), col("cod_provincia"), col("anio"), col("semana"),
                        coalesce(col("interpolado"), lit(false))
                                .or(coalesce(col("previo_interpolado"), lit(false))).as("estimada"));
        Dataset<Row> semanas = spark.read().parquet(processed + "/features")
                .join(calendario, new String[] {"anio", "semana"}, "left")
                .join(estimadas, new String[] {"enfermedad", "cod_provincia", "anio", "semana"}, "left")
                .select(col("enfermedad"), col("cod_provincia"), col("anio"), col("semana"), col("idx"),
                        col("inicio"), col("fin"), col("casos"), col("tasa_100k"), col("media"), col("umbral"),
                        col("brote").cast("int").as("brote"), col("lluvia_mm"), col("lluvia_fuente"),
                        col("lluvia_anomalia"), col("temp_media_c"), col("humedad_media_pct"),
                        col("agua_estancada_pct"), col("estimada"));
        escribir(semanas, "semana_provincia", url, conexion);

        Dataset<Row> predicciones = spark.read().parquet(processed + "/predicciones")
                .select(col("enfermedad"), col("horizonte").cast("int").as("horizonte"), col("cod_provincia"),
                        col("anio"), col("semana"), col("idx"), col("modelo"), col("probabilidad"),
                        col("nivel"), col("ranking").cast("int").as("ranking"),
                        col("brote_real").cast("double").as("brote_real"));
        escribir(predicciones, "prediccion", url, conexion);

        escribir(spark.read().parquet(models + "/metricas"), "metrica", url, conexion);
        escribir(spark.read().json(models + "/elegidos")
                .select(col("enfermedad"), col("horizonte").cast("int").as("horizonte"), col("modelo"),
                        col("umbral"), col("ruta"), col("importancias")),
                "modelo_elegido", url, conexion);

        escribir(spark.read().json(models + "/lineal")
                .select(col("enfermedad"), col("horizonte").cast("int").as("horizonte"),
                        to_json(struct(col("umbral"), col("intercepto"), col("variables"), col("regiones"))).as("definicion")),
                "modelo_lineal", url, conexion);

        Dataset<Row> features = spark.read().parquet(processed + "/features");
        Dataset<Row> variables = null;
        for (String enfermedad : new String[] {"dengue", "leptospirosis"}) {
            Column[] numericas = Arrays.stream(Datos.NUMERICAS).map(n -> col(n)).toArray(Column[]::new);
            Dataset<Row> v = Datos.paraPrediccion(features, enfermedad)
                    .select(col("enfermedad"), col("cod_provincia"), col("anio"), col("semana"), col("region"),
                            to_json(struct(numericas)).as("valores"));
            variables = variables == null ? v : variables.union(v);
        }
        escribir(variables, "variables_semana", url, conexion);

        System.out.println("[kadi-serving] listo");
        spark.stop();
    }

    /** Provincias de kadi-common con su población, centroide y límite (GeoJSON de HDX). */
    private static Dataset<Row> provincias(SparkSession spark, String raw) {
        List<Row> filas = new ArrayList<>();
        for (Provincia p : Provincias.todas()) {
            filas.add(RowFactory.create(p.codigo(), p.nombre(), p.region().name().toLowerCase()));
        }
        Dataset<Row> base = spark.createDataFrame(filas, ESQ_PROVINCIA);
        Dataset<Row> poblacion = spark.read().option("header", true).csv(raw + "/poblacion/provincias.csv")
                .select(col("cod_provincia"), col("poblacion_2020").cast("long").as("poblacion"),
                        col("area_km2").cast("double").as("area_km2"),
                        col("densidad_hab_km2").cast("double").as("densidad_hab_km2"),
                        col("lat_centroide").cast("double").as("lat"), col("lon_centroide").cast("double").as("lon"));
        Dataset<Row> limites = spark.read().option("multiLine", true).json(raw + "/cartografia/ecu_adm1.geojson")
                .select(explode(col("features")).as("f"))
                .select(substring(col("f.properties.adm1_srcid"), 3, 2).as("cod_provincia"),
                        to_json(col("f.geometry")).as("geojson"));
        return base.join(poblacion, "cod_provincia").join(limites, new String[] {"cod_provincia"}, "left");
    }

    private static void escribir(Dataset<Row> datos, String tabla, String url, Properties conexion) {
        long inicio = System.currentTimeMillis();
        datos.cache();
        long filas = datos.count();
        datos.coalesce(4).write()
                .mode(SaveMode.Overwrite)
                .option("truncate", true)
                .option("batchsize", 5000)
                .jdbc(url, tabla, conexion);
        datos.unpersist();
        System.out.printf("[kadi-serving] %-17s %,9d filas (%.1f s)%n", tabla, filas,
                (System.currentTimeMillis() - inicio) / 1000.0);
    }

    private static void ejecutarScript(Connection c, String script) throws SQLException {
        StringBuilder sinComentarios = new StringBuilder();
        for (String linea : script.split("\n")) {
            if (!linea.strip().startsWith("--")) {
                sinComentarios.append(linea).append('\n');
            }
        }
        try (Statement s = c.createStatement()) {
            for (String sentencia : sinComentarios.toString().split(";")) {
                if (!sentencia.isBlank()) {
                    s.execute(sentencia);
                }
            }
        }
    }

    private static String leerRecurso(String nombre) {
        try (InputStream in = ServicioApp.class.getResourceAsStream(nombre)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, String> leerOpciones(String[] args) {
        Map<String, String> opciones = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("Opción inválida: " + args[i]);
            }
            opciones.put(args[i].substring(2), args[++i]);
        }
        return opciones;
    }
}
