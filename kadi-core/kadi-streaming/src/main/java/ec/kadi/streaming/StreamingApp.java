package ec.kadi.streaming;

import ec.kadi.ml.Calibracion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.apache.spark.ml.PipelineModel;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.StreamingQueryException;
import org.apache.spark.sql.streaming.Trigger;

/**
 * Capa de velocidad de KADI: Spark Structured Streaming desde Kafka hasta {@code alertas-riesgo}.
 *
 * <pre>
 * spark-submit --jars (conector de Kafka) --class ec.kadi.streaming.StreamingApp kadi-streaming.jar
 *     [--bootstrap kafka:9092] [--trigger 5] [--checkpoint hdfs://namenode:8020/checkpoints/streaming]
 *     [--processed hdfs://namenode:8020/processed] [--models hdfs://namenode:8020/models]
 * </pre>
 *
 * Lee los tópicos {@code casos-reportados}, {@code clima} y {@code satelite-agua} y procesa un
 * micro-lote cada {@code --trigger} segundos. La primera vez empieza en los mensajes nuevos; después
 * retoma donde quedó, gracias al checkpoint: lo que llegue con KADI apagado se procesa al encenderlo.
 */
public final class StreamingApp {

    private StreamingApp() {
    }

    public static void main(String[] args) throws TimeoutException, StreamingQueryException {
        Map<String, String> opciones = leerOpciones(args);
        String processed = opciones.getOrDefault("processed", "hdfs://namenode:8020/processed");
        String models = opciones.getOrDefault("models", "hdfs://namenode:8020/models");
        String bootstrap = opciones.getOrDefault("bootstrap", "kafka:9092");
        String trigger = opciones.getOrDefault("trigger", "5") + " seconds";
        String checkpoint = opciones.getOrDefault("checkpoint",
                "hdfs://namenode:8020/checkpoints/streaming");

        SparkSession spark = SparkSession.builder().appName("kadi-streaming").getOrCreate();
        spark.sparkContext().setLogLevel("WARN");

        Dataset<Row> features = spark.read().parquet(processed + "/features").cache();
        System.out.printf("[kadi-streaming] histórico: %,d filas de %s/features%n", features.count(), processed);

        List<ModeloCargado> modelos = new ArrayList<>();
        for (Row r : spark.read().json(models + "/elegidos").collectAsList()) {
            List<PipelineModel> componentes = new ArrayList<>();
            for (String familia : ((String) r.getAs("componentes")).split(",")) {
                componentes.add(PipelineModel.load(r.getAs("ruta") + "/" + familia));
            }
            ModeloCargado m = new ModeloCargado(
                    r.getAs("enfermedad"), ((Number) r.getAs("horizonte")).intValue(), r.getAs("modelo"),
                    ((Number) r.getAs("umbral")).doubleValue(),
                    new Calibracion(((Number) r.getAs("calibracion_a")).doubleValue(),
                            ((Number) r.getAs("calibracion_b")).doubleValue()),
                    componentes,
                    ModeloCargado.factores(r.getAs("importancias")));
            modelos.add(m);
            System.out.printf("[kadi-streaming] modelo %s h%d: %s, umbral %.2f%n",
                    m.enfermedad(), m.horizonte(), m.nombre(), m.umbral());
        }

        Dataset<Row> entrada = spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", bootstrap)
                .option("subscribe", "casos-reportados,clima,satelite-agua")
                .option("startingOffsets", "latest")
                .option("failOnDataLoss", "false")
                .load();

        StreamingQuery consulta = entrada.writeStream()
                .queryName("kadi-alertas")
                .foreachBatch(new ProcesadorLote(features, modelos, bootstrap))
                .trigger(Trigger.ProcessingTime(trigger))
                .option("checkpointLocation", checkpoint)
                .start();
        System.out.printf("[kadi-streaming] escuchando Kafka en %s; alertas hacia %s%n",
                bootstrap, ProcesadorLote.TOPICO_ALERTAS);
        consulta.awaitTermination();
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
