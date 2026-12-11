package ec.kadi.ml;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.round;
import static org.apache.spark.sql.functions.row_number;
import static org.apache.spark.sql.functions.when;

import ec.kadi.common.Niveles;
import ec.kadi.ml.modelos.Candidato;
import ec.kadi.ml.modelos.RegresionLogistica;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.spark.ml.PipelineModel;
import org.apache.spark.ml.evaluation.BinaryClassificationEvaluator;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.SaveMode;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.expressions.Window;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Fase 3 de KADI: entrena, valida y compara los modelos de riesgo de brote.
 *
 * <pre>
 * spark-submit --class ec.kadi.ml.MlApp kadi-ml.jar
 *     [--processed hdfs://namenode:8020/processed] [--models hdfs://namenode:8020/models]
 * </pre>
 *
 * Para cada enfermedad y horizonte (2, 3 y 4 semanas):
 * <ol>
 *   <li>validación walk-forward dentro de 2020–2024: entrenar hasta el año anterior y
 *       validar en 2022, 2023 y 2024;</li>
 *   <li>probabilidades calibradas (ver {@link Calibracion}) y niveles fijos ({@link Niveles}); las
 *       métricas cuentan como aviso desde el riesgo medio, para dar prioridad al recall;</li>
 *   <li>el ganador es el candidato con mayor AUC PR en validación; la persistencia ("si hay
 *       brote ahora, habrá brote") es la línea base;</li>
 *   <li>cada candidato se reentrena con 2020–2024 y se prueba en 2025–2026.</li>
 * </ol>
 *
 * Escribe en /models los modelos ganadores, sus umbrales y la tabla de métricas, y en
 * /processed/predicciones las probabilidades del ganador para el dashboard.
 */
public final class MlApp {

    static final String[] ENFERMEDADES = {"dengue", "leptospirosis"};
    static final int[] HORIZONTES = {2, 3, 4};
    static final int[] ANIOS_VALIDACION = {2022, 2023, 2024};
    static final int ENTRENAMIENTO_HASTA = 2024;
    static final int VENTANA_ANTICIPACION = 6;
    static final String PERSISTENCIA = "persistencia";
    static final String LINEAL = RegresionLogistica.NOMBRE;
    static final String ENSAMBLE = "ensamble";
    /** Horizonte con el que se ajustan los hiperparámetros de cada familia. */
    static final int HORIZONTE_AJUSTE = 3;

    private static final StructType ESQUEMA_METRICAS = new StructType()
            .add("enfermedad", DataTypes.StringType)
            .add("horizonte", DataTypes.IntegerType)
            .add("modelo", DataTypes.StringType)
            .add("conjunto", DataTypes.StringType)
            .add("ganador", DataTypes.BooleanType)
            .add("umbral", DataTypes.DoubleType)
            .add("recall", DataTypes.DoubleType)
            .add("precision", DataTypes.DoubleType)
            .add("f1", DataTypes.DoubleType)
            .add("f2", DataTypes.DoubleType)
            .add("auc_roc", DataTypes.DoubleType)
            .add("auc_pr", DataTypes.DoubleType)
            .add("vp", DataTypes.LongType)
            .add("fp", DataTypes.LongType)
            .add("fn", DataTypes.LongType)
            .add("vn", DataTypes.LongType)
            .add("tasa_alertas", DataTypes.DoubleType)
            .add("episodios", DataTypes.IntegerType)
            .add("detectados", DataTypes.IntegerType)
            .add("anticipacion_semanas", DataTypes.DoubleType)
            .add("configuracion", DataTypes.StringType)
            .add("precision_alto", DataTypes.DoubleType);

    private static final StructType ESQUEMA_ELEGIDOS = new StructType()
            .add("enfermedad", DataTypes.StringType)
            .add("horizonte", DataTypes.IntegerType)
            .add("modelo", DataTypes.StringType)
            .add("umbral", DataTypes.DoubleType)
            .add("ruta", DataTypes.StringType)
            .add("importancias", DataTypes.StringType)
            .add("componentes", DataTypes.StringType)
            .add("calibracion_a", DataTypes.DoubleType)
            .add("calibracion_b", DataTypes.DoubleType);

    private static final StructType ESQUEMA_AJUSTES = new StructType()
            .add("enfermedad", DataTypes.StringType)
            .add("modelo", DataTypes.StringType)
            .add("configuracion", DataTypes.StringType)
            .add("auc_pr_validacion", DataTypes.DoubleType)
            .add("elegida", DataTypes.BooleanType);

    private MlApp() {
    }

    /** Predicciones de un candidato, ya reunidas en el driver. */
    private record Predicciones(Dataset<Row> datos, List<Metricas.Punto> puntos, Map<String, Set<Integer>> idxPorProvincia,
                                Map<String, Map<Integer, Double>> scores) {

        Map<String, Set<Integer>> alertas(double umbral) {
            Map<String, Set<Integer>> alertas = new HashMap<>();
            scores.forEach((prov, porIdx) -> porIdx.forEach((idx, score) -> {
                if (score >= umbral) {
                    alertas.computeIfAbsent(prov, k -> new HashSet<>()).add(idx);
                }
            }));
            return alertas;
        }
    }

    public static void main(String[] args) {
        Map<String, String> opciones = leerOpciones(args);
        String processed = opciones.getOrDefault("processed", "hdfs://namenode:8020/processed");
        String models = opciones.getOrDefault("models", "hdfs://namenode:8020/models");
        String mlflow = opciones.getOrDefault("mlflow", "http://mlflow:5000");

        SparkSession spark = SparkSession.builder().appName("kadi-ml").getOrCreate();
        spark.sparkContext().setLogLevel("WARN");
        try {
            ejecutar(spark, processed, models, mlflow);
        } finally {
            spark.stop();
        }
    }

    private static void ejecutar(SparkSession spark, String processed, String models, String mlflow) {
        Dataset<Row> features = spark.read().parquet(processed + "/features").cache();
        BinaryClassificationEvaluator evaluador = new BinaryClassificationEvaluator()
                .setLabelCol(Candidato.LABEL)
                .setRawPredictionCol("score");

        List<Row> metricas = new ArrayList<>();
        List<Row> elegidos = new ArrayList<>();
        List<Row> lineales = new ArrayList<>();
        List<Row> ajustes = new ArrayList<>();
        Dataset<Row> predicciones = null;

        for (String enfermedad : ENFERMEDADES) {
            Map<String, TreeMap<Integer, Integer>> brotes = brotes(features, enfermedad);
            int[] validacion = rangoIdx(features, 2023, 2024);
            int[] prueba = rangoIdx(features, ENTRENAMIENTO_HASTA + 1, 9999);

            // ajuste de hiperparámetros: una vez por enfermedad, con el horizonte central
            List<Candidato> mejores = ajustar(features, enfermedad, evaluador, ajustes);

            for (int h : HORIZONTES) {
                long inicio = System.currentTimeMillis();
                Dataset<Row> datos = Datos.preparar(features, enfermedad, h).cache();
                Dataset<Row> entrenamiento = datos.filter(col("anio").leq(ENTRENAMIENTO_HASTA));
                Dataset<Row> datosPrueba = datos.filter(col("anio").gt(ENTRENAMIENTO_HASTA));

                Map<String, Predicciones> enValidacion = new LinkedHashMap<>();
                Map<String, Predicciones> enPrueba = new LinkedHashMap<>();
                Map<String, Candidato> configuracion = new LinkedHashMap<>();

                Dataset<Row> datosValidacion = datos.filter(col("anio").between(ANIOS_VALIDACION[0], ENTRENAMIENTO_HASTA));
                enValidacion.put(PERSISTENCIA, reunir(persistencia(datosValidacion)));
                enPrueba.put(PERSISTENCIA, reunir(persistencia(datosPrueba)));

                List<Dataset<Row>> validacionFamilias = new ArrayList<>();
                List<Dataset<Row>> pruebaFamilias = new ArrayList<>();
                for (Candidato candidato : mejores) {
                    Dataset<Row> fuera = walkForward(candidato, datos).cache();
                    Dataset<Row> enTest = Entrenamiento.puntuar(Entrenamiento.entrenar(candidato, entrenamiento), datosPrueba).cache();
                    enValidacion.put(candidato.nombre(), reunir(fuera));
                    enPrueba.put(candidato.nombre(), reunir(enTest));
                    configuracion.put(candidato.nombre(), candidato);
                    validacionFamilias.add(fuera);
                    pruebaFamilias.add(enTest);
                }
                // ensamble: promedio de las probabilidades de las tres familias
                enValidacion.put(ENSAMBLE, reunir(Entrenamiento.promedio(validacionFamilias).cache()));
                enPrueba.put(ENSAMBLE, reunir(Entrenamiento.promedio(pruebaFamilias).cache()));

                // ganador por AUC PR en validación
                String ganador = null;
                double mejorPr = -1;
                for (Map.Entry<String, Predicciones> e : enValidacion.entrySet()) {
                    double pr = auc(evaluador, e.getValue().datos(), "areaUnderPR");
                    if (!e.getKey().equals(PERSISTENCIA) && pr > mejorPr) {
                        mejorPr = pr;
                        ganador = e.getKey();
                    }
                }

                // Las probabilidades se calibran con las semanas desde 2025: en las de validación los
                // brotes salen más raros de lo real, porque el canal endémico se calcula con esos años.
                Map<String, Calibracion> calibraciones = new HashMap<>();
                for (String modelo : enValidacion.keySet()) {
                    if (modelo.equals(PERSISTENCIA)) {
                        continue;
                    }
                    Predicciones sinCalibrar = enPrueba.get(modelo);
                    Calibracion c = Calibracion.ajustar(sinCalibrar.puntos());
                    calibraciones.put(modelo, c);
                    if (modelo.equals(ganador)) {
                        comprobarCalibracion(enfermedad, h, sinCalibrar.datos());
                    }
                    enValidacion.put(modelo, reunir(calibrar(enValidacion.get(modelo).datos(), c)));
                    enPrueba.put(modelo, reunir(calibrar(sinCalibrar.datos(), c)));
                }

                for (String modelo : enValidacion.keySet()) {
                    boolean esGanador = modelo.equals(ganador);
                    String config = describir(modelo, configuracion);
                    metricas.add(fila(enfermedad, h, modelo, "validacion", esGanador, Niveles.MEDIO, enValidacion.get(modelo),
                            evaluador, brotes, validacion, config));
                    metricas.add(fila(enfermedad, h, modelo, "prueba", esGanador, Niveles.MEDIO, enPrueba.get(modelo),
                            evaluador, brotes, prueba, config));
                }

                // modelo de producción: las mismas configuraciones, reentrenadas con todas las semanas con etiqueta
                List<String> componentes = ganador.equals(ENSAMBLE)
                        ? new ArrayList<>(configuracion.keySet()) : List.of(ganador);
                String ruta = models + "/" + enfermedad + "/h" + h;
                Map<String, PipelineModel> produccion = new LinkedHashMap<>();
                for (String familia : configuracion.keySet()) {
                    if (componentes.contains(familia) || familia.equals(LINEAL)) {
                        produccion.put(familia, Entrenamiento.entrenar(configuracion.get(familia), datos));
                    }
                }
                for (String familia : componentes) {
                    guardar(produccion.get(familia), ruta + "/" + familia);
                }
                Calibracion calibracion = calibraciones.get(ganador);
                PipelineModel paraImportancias = produccion.get(ganador.equals(ENSAMBLE) ? LINEAL : ganador);
                elegidos.add(RowFactory.create(enfermedad, h, ganador, Niveles.ALTO, ruta,
                        Entrenamiento.importancias(paraImportancias, datos), String.join(",", componentes),
                        calibracion.a(), calibracion.b()));

                // la regresión logística de producción se exporta siempre: explica cada predicción y alimenta el simulador
                lineales.add(Lineal.exportar(enfermedad, h, Niveles.ALTO, calibraciones.get(LINEAL), produccion.get(LINEAL), datos));

                // semanas recientes cuya etiqueta todavía no se conoce: son el "riesgo de hoy" del dashboard
                Dataset<Row> recientes = Datos.paraPrediccion(features, enfermedad)
                        .filter(col("anio").gt(ENTRENAMIENTO_HASTA))
                        .join(datosPrueba.select("cod_provincia", "idx"), new String[] {"cod_provincia", "idx"}, "left_anti");
                List<PipelineModel> delGanadorEnProduccion = new ArrayList<>();
                for (String familia : componentes) {
                    delGanadorEnProduccion.add(produccion.get(familia));
                }
                Dataset<Row> sinEtiqueta = calibrar(
                        Entrenamiento.puntuarPromedio(delGanadorEnProduccion, recientes), calibracion);

                Dataset<Row> delGanador = enValidacion.get(ganador).datos().union(enPrueba.get(ganador).datos())
                        .union(sinEtiqueta)
                        .withColumn("horizonte", lit(h))
                        .withColumn("modelo", lit(ganador))
                        .withColumn("probabilidad", round(col("score"), 4))
                        .withColumn("nivel", when(col("score").geq(Niveles.ALTO), lit("alto"))
                                .when(col("score").geq(Niveles.MEDIO), lit("medio"))
                                .otherwise(lit("bajo")))
                        .withColumnRenamed(Candidato.LABEL, "brote_real")
                        .drop("score");
                predicciones = predicciones == null ? delGanador : predicciones.union(delGanador);

                System.out.printf("[kadi-ml] %s h%d: ganador %s (AUC PR validación %.3f) en %.0f s%n",
                        enfermedad, h, ganador, mejorPr, (System.currentTimeMillis() - inicio) / 1000.0);
            }
        }

        SparkSession s = features.sparkSession();
        Dataset<Row> tablaMetricas = s.createDataFrame(metricas, ESQUEMA_METRICAS);
        tablaMetricas.coalesce(1).write().mode(SaveMode.Overwrite).parquet(models + "/metricas");
        tablaMetricas.coalesce(1).write().mode(SaveMode.Overwrite).option("header", true).csv(models + "/metricas_csv");
        s.createDataFrame(elegidos, ESQUEMA_ELEGIDOS).coalesce(1).write().mode(SaveMode.Overwrite).json(models + "/elegidos");
        s.createDataFrame(lineales, Lineal.ESQUEMA).coalesce(1).write().mode(SaveMode.Overwrite).json(models + "/lineal");
        Dataset<Row> tablaAjustes = s.createDataFrame(ajustes, ESQUEMA_AJUSTES);
        tablaAjustes.coalesce(1).write().mode(SaveMode.Overwrite).option("header", true).csv(models + "/ajustes_csv");

        new Mlflow(mlflow).registrar(metricas, elegidos, Map.of(
                "entrenamiento", "2020-" + ENTRENAMIENTO_HASTA,
                "validacion", "walk-forward " + ANIOS_VALIDACION[0] + "-" + ANIOS_VALIDACION[ANIOS_VALIDACION.length - 1],
                "prueba", (ENTRENAMIENTO_HASTA + 1) + " en adelante",
                "variables", String.valueOf(Datos.NUMERICAS.length),
                "filas_features", String.valueOf(features.count())));

        predicciones
                .withColumn("ranking", row_number().over(Window
                        .partitionBy("enfermedad", "horizonte", "anio", "semana")
                        .orderBy(col("probabilidad").desc())))
                .repartition(col("anio"), col("semana"))
                .write().mode(SaveMode.Overwrite).partitionBy("anio", "semana")
                .parquet(processed + "/predicciones");

        System.out.println("[kadi-ml] métricas (validación 2022-2024 y prueba 2025-2026):");
        tablaMetricas
                .select(col("enfermedad"), col("horizonte").as("h"), col("modelo"), col("conjunto"), col("ganador"),
                        col("umbral"), round(col("recall"), 3).as("recall"), round(col("precision"), 3).as("precision"),
                        round(col("f1"), 3).as("f1"), round(col("auc_roc"), 3).as("auc_roc"),
                        round(col("auc_pr"), 3).as("auc_pr"), round(col("tasa_alertas"), 3).as("alertas"), col("episodios"), col("detectados"),
                        round(col("anticipacion_semanas"), 2).as("anticip"))
                .orderBy("enfermedad", "h", "conjunto", "modelo")
                .show(200, false);
        System.out.println("[kadi-ml] ajuste de hiperparámetros (horizonte " + HORIZONTE_AJUSTE + "):");
        tablaAjustes.orderBy("enfermedad", "modelo", "configuracion").show(100, false);
        s.createDataFrame(elegidos, ESQUEMA_ELEGIDOS).show(false);
        System.out.println("[kadi-ml] listo");
    }

    /**
     * Elige, para cada familia, la configuración con mejor AUC PR en la validación walk-forward
     * con el horizonte de ajuste. Las demás configuraciones quedan registradas en {@code ajustes}.
     */
    private static List<Candidato> ajustar(Dataset<Row> features, String enfermedad,
                                           BinaryClassificationEvaluator evaluador, List<Row> ajustes) {
        Dataset<Row> datos = Datos.preparar(features, enfermedad, HORIZONTE_AJUSTE).cache();
        List<Candidato> mejores = new ArrayList<>();
        for (List<Candidato> familia : Candidato.variantesPorFamilia()) {
            Candidato mejor = null;
            double mejorPr = -1;
            Map<Candidato, Double> resultados = new LinkedHashMap<>();
            for (Candidato c : familia) {
                double pr = auc(evaluador, walkForward(c, datos), "areaUnderPR");
                resultados.put(c, pr);
                if (pr > mejorPr) {
                    mejorPr = pr;
                    mejor = c;
                }
            }
            for (Map.Entry<Candidato, Double> r : resultados.entrySet()) {
                ajustes.add(RowFactory.create(enfermedad, r.getKey().nombre(), r.getKey().configuracion(),
                        r.getValue(), r.getKey().equals(mejor)));
            }
            System.out.printf("[kadi-ml] %s: %s con %s (AUC PR validación %.3f)%n",
                    enfermedad, mejor.nombre(), mejor.configuracion(), mejorPr);
            mejores.add(mejor);
        }
        datos.unpersist();
        return mejores;
    }

    /** Predicciones fuera de muestra: cada año de validación con un modelo entrenado con los anteriores. */
    private static Dataset<Row> walkForward(Candidato candidato, Dataset<Row> datos) {
        Dataset<Row> fuera = null;
        for (int anio : ANIOS_VALIDACION) {
            PipelineModel modelo = Entrenamiento.entrenar(candidato, datos.filter(col("anio").lt(anio)));
            Dataset<Row> p = Entrenamiento.puntuar(modelo, datos.filter(col("anio").equalTo(anio)));
            fuera = fuera == null ? p : fuera.union(p);
        }
        return fuera;
    }

    private static Dataset<Row> calibrar(Dataset<Row> predicciones, Calibracion c) {
        return predicciones.withColumn("score", c.columna(col("score")));
    }

    /** Comprueba la calibración a ciegas: se ajusta con el primer año de prueba y se mide en los siguientes. */
    private static void comprobarCalibracion(String enfermedad, int h, Dataset<Row> prueba) {
        int primero = ENTRENAMIENTO_HASTA + 1;
        Calibracion c = Calibracion.ajustar(reunir(prueba.filter(col("anio").equalTo(primero))).puntos());
        Metricas.Resumen r = Metricas.evaluar(
                reunir(calibrar(prueba.filter(col("anio").gt(primero)), c)).puntos(), Niveles.ALTO);
        System.out.printf("[kadi-ml] %s h%d: calibrado con %d y medido después, alto acierta %.0f %% y detecta %.0f %% de los brotes (%d alertas)%n",
                enfermedad, h, primero, 100 * r.precision(), 100 * r.recall(), r.vp() + r.fp());
    }

    private static String describir(String modelo, Map<String, Candidato> configuracion) {
        if (modelo.equals(PERSISTENCIA)) {
            return "brote esta semana = brote futuro";
        }
        if (modelo.equals(ENSAMBLE)) {
            return "promedio de " + String.join(", ", configuracion.keySet());
        }
        return configuracion.get(modelo).configuracion();
    }

    private static void guardar(PipelineModel modelo, String ruta) {
        try {
            modelo.write().overwrite().save(ruta);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException("No se pudo guardar el modelo en " + ruta, e);
        }
    }

    /** Línea base: la probabilidad de brote futuro es 1 si hay brote esta semana. */
    private static Dataset<Row> persistencia(Dataset<Row> datos) {
        return datos.withColumn("score", coalesce(col("brote"), lit(0.0)))
                .select("enfermedad", "cod_provincia", "anio", "semana", "idx", Candidato.LABEL, "score")
                .cache();
    }

    private static Predicciones reunir(Dataset<Row> datos) {
        List<Metricas.Punto> puntos = new ArrayList<>();
        Map<String, Set<Integer>> idx = new HashMap<>();
        Map<String, Map<Integer, Double>> scores = new HashMap<>();
        for (Row r : datos.select("cod_provincia", "idx", Candidato.LABEL, "score").collectAsList()) {
            String prov = r.getString(0);
            int i = r.getInt(1);
            double score = r.getDouble(3);
            puntos.add(new Metricas.Punto(score, (int) r.getDouble(2)));
            idx.computeIfAbsent(prov, k -> new HashSet<>()).add(i);
            scores.computeIfAbsent(prov, k -> new HashMap<>()).put(i, score);
        }
        return new Predicciones(datos, puntos, idx, scores);
    }

    private static Row fila(String enfermedad, int h, String modelo, String conjunto, boolean ganador, double umbral,
                            Predicciones p, BinaryClassificationEvaluator evaluador,
                            Map<String, TreeMap<Integer, Integer>> brotes, int[] rango, String configuracion) {
        Metricas.Resumen r = Metricas.evaluar(p.puntos(), umbral);
        Anticipacion.Resultado a = Anticipacion.calcular(brotes, p.alertas(umbral), rango[0], rango[1], VENTANA_ANTICIPACION);
        return RowFactory.create(enfermedad, h, modelo, conjunto, ganador, umbral,
                r.recall(), r.precision(), r.f1(), r.f2(),
                auc(evaluador, p.datos(), "areaUnderROC"), auc(evaluador, p.datos(), "areaUnderPR"),
                r.vp(), r.fp(), r.fn(), r.vn(), Metricas.tasaAlertas(r), a.episodios(), a.detectados(), a.semanasPromedio(),
                configuracion, Metricas.evaluar(p.puntos(), Niveles.ALTO).precision());
    }

    private static double auc(BinaryClassificationEvaluator evaluador, Dataset<Row> datos, String metrica) {
        return evaluador.setMetricName(metrica).evaluate(datos);
    }

    /** Serie de brotes por provincia (índice de semana → 0/1) para medir la anticipación. */
    private static Map<String, TreeMap<Integer, Integer>> brotes(Dataset<Row> features, String enfermedad) {
        Map<String, TreeMap<Integer, Integer>> series = new HashMap<>();
        for (Row r : features.filter(col("enfermedad").equalTo(enfermedad)).filter(col("brote").isNotNull())
                .select("cod_provincia", "idx", "brote").collectAsList()) {
            series.computeIfAbsent(r.getString(0), k -> new TreeMap<>()).put(r.getInt(1), r.getInt(2));
        }
        return series;
    }

    private static int[] rangoIdx(Dataset<Row> features, int desde, int hasta) {
        Row r = features.filter(col("anio").between(desde, hasta))
                .agg(org.apache.spark.sql.functions.min("idx"), org.apache.spark.sql.functions.max("idx"))
                .first();
        return new int[] {r.getInt(0), r.getInt(1)};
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
