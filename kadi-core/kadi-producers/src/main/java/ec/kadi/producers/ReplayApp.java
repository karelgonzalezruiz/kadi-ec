package ec.kadi.producers;

import static org.apache.spark.sql.functions.col;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;

/**
 * Reproduce el histórico de /processed hacia Kafka, una semana epidemiológica cada
 * {@code --segundos} segundos, como si los datos llegaran en tiempo real.
 *
 * <pre>
 * spark-submit --class ec.kadi.producers.ReplayApp kadi-producers.jar
 *     [--desde 2025-1] [--hasta 2026-53] [--segundos 10]
 *     [--processed hdfs://namenode:8020/processed] [--bootstrap kafka:9092]
 * </pre>
 *
 * En cada semana se publica primero el ambiente ({@code clima} y {@code satelite-agua}) y
 * después los casos ({@code casos-reportados}), para que el streaming ya tenga el clima
 * cuando llegan los casos. La clave de cada mensaje es el código de provincia, así los
 * mensajes de una provincia quedan en la misma partición y en orden.
 */
public final class ReplayApp {

    static final String TOPICO_ERRORES = "ingesta-errores";
    private static final ObjectMapper JSON = new ObjectMapper();

    private ReplayApp() {
    }

    public static void main(String[] args) throws InterruptedException {
        Map<String, String> opciones = leerOpciones(args);
        String processed = opciones.getOrDefault("processed", "hdfs://namenode:8020/processed");
        String bootstrap = opciones.getOrDefault("bootstrap", "kafka:9092");
        String[] desde = opciones.getOrDefault("desde", "2025-1").split("-");
        String[] hasta = opciones.getOrDefault("hasta", "2099-53").split("-");
        double segundos = Double.parseDouble(opciones.getOrDefault("segundos", "10"));

        SparkSession spark = SparkSession.builder().appName("kadi-replay").getOrCreate();
        spark.sparkContext().setLogLevel("WARN");

        int idxDesde = idx(spark, processed, Integer.parseInt(desde[0]), Integer.parseInt(desde[1]), true);
        int idxHasta = idx(spark, processed, Integer.parseInt(hasta[0]), Integer.parseInt(hasta[1]), false);
        List<Replayer> replayers = List.of(new ReplayerClima(), new ReplayerAgua(), new ReplayerCasos());
        Map<String, Map<Integer, List<Replayer.Mensaje>>> porTopico = new HashMap<>();
        TreeSet<Integer> semanas = new TreeSet<>();
        for (Replayer r : replayers) {
            Map<Integer, List<Replayer.Mensaje>> m = r.mensajesPorSemana(spark, processed, idxDesde, idxHasta);
            porTopico.put(r.topico(), m);
            semanas.addAll(m.keySet());
        }
        Map<Integer, String> etiquetas = etiquetas(spark, processed, idxDesde, idxHasta);
        spark.stop();

        System.out.printf("[kadi-replay] %d semanas, una cada %.1f s, hacia %s%n", semanas.size(), segundos, bootstrap);
        AtomicInteger fallidos = new AtomicInteger();
        try (KafkaProducer<String, String> productor = new KafkaProducer<>(propiedades(bootstrap))) {
            for (int semana : semanas) {
                StringBuilder resumen = new StringBuilder();
                for (Replayer r : replayers) {
                    List<Replayer.Mensaje> mensajes = porTopico.get(r.topico()).getOrDefault(semana, List.of());
                    for (Replayer.Mensaje m : mensajes) {
                        productor.send(new ProducerRecord<>(m.topico(), m.clave(), m.valor()), (meta, error) -> {
                            if (error != null) {
                                // el mensaje no llegó a su tópico: queda en la dead letter queue con el motivo
                                fallidos.incrementAndGet();
                                productor.send(new ProducerRecord<>(TOPICO_ERRORES, m.topico(), error(m, error)));
                            }
                        });
                    }
                    resumen.append(String.format(" %s=%d", r.topico(), mensajes.size()));
                }
                productor.flush();
                System.out.printf("[kadi-replay] %s:%s%n", etiquetas.getOrDefault(semana, "idx " + semana), resumen);
                Thread.sleep((long) (segundos * 1000));
            }
        }
        System.out.printf("[kadi-replay] listo (%d mensajes enviados a %s)%n", fallidos.get(), TOPICO_ERRORES);
    }

    /** Registro de la dead letter queue, con el mismo formato que kadi-streaming y la API. */
    static String error(Replayer.Mensaje m, Exception e) {
        Map<String, Object> registro = new LinkedHashMap<>();
        registro.put("topico", m.topico());
        registro.put("mensaje", m.valor());
        registro.put("motivo", "no se pudo publicar: " + e.getClass().getSimpleName() + " " + e.getMessage());
        registro.put("origen", "kadi-replay");
        registro.put("detectado", Instant.now().toString());
        try {
            return JSON.writeValueAsString(registro);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Properties propiedades(String bootstrap) {
        Properties p = new Properties();
        p.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        p.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        p.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        p.put(ProducerConfig.ACKS_CONFIG, "all");
        p.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true");
        p.put(ProducerConfig.LINGER_MS_CONFIG, "20");
        p.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "gzip");
        return p;
    }

    /** Índice correlativo de la semana pedida, o el más cercano dentro de los datos. */
    private static int idx(SparkSession spark, String processed, int anio, int semana, boolean desde) {
        var calendario = spark.read().parquet(processed + "/ambiente_semanal").select("anio", "semana", "idx").distinct();
        var condicion = desde
                ? col("anio").gt(anio).or(col("anio").equalTo(anio).and(col("semana").geq(semana)))
                : col("anio").lt(anio).or(col("anio").equalTo(anio).and(col("semana").leq(semana)));
        Row r = calendario.filter(condicion).agg(desde
                ? org.apache.spark.sql.functions.min("idx")
                : org.apache.spark.sql.functions.max("idx")).first();
        if (r.isNullAt(0)) {
            throw new IllegalArgumentException("No hay datos en el rango pedido");
        }
        return r.getInt(0);
    }

    private static Map<Integer, String> etiquetas(SparkSession spark, String processed, int desde, int hasta) {
        Map<Integer, String> etiquetas = new HashMap<>();
        for (Row r : spark.read().parquet(processed + "/ambiente_semanal")
                .filter(col("idx").between(desde, hasta))
                .select("idx", "anio", "semana").distinct().collectAsList()) {
            etiquetas.put(r.getInt(0), String.format("%d-SE%02d", r.getInt(1), r.getInt(2)));
        }
        return etiquetas;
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
