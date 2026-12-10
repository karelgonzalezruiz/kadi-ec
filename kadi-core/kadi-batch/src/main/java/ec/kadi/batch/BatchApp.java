package ec.kadi.batch;

import ec.kadi.batch.etapas.AmbienteSemanal;
import ec.kadi.batch.etapas.CanalEndemico;
import ec.kadi.batch.etapas.CasosSemanales;
import ec.kadi.batch.etapas.Etapa;
import ec.kadi.batch.etapas.Validacion;
import ec.kadi.batch.etapas.Variables;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.spark.sql.SparkSession;

/**
 * Capa batch de KADI: de /raw a /processed.
 *
 * <pre>
 * spark-submit --class ec.kadi.batch.BatchApp kadi-batch.jar
 *     [--raw hdfs://namenode:8020/raw]
 *     [--processed hdfs://namenode:8020/processed]
 *     [--entrenamiento-hasta 2024]
 * </pre>
 *
 * Resultados en /processed: casos_semanales y ambiente_semanal (particionados por año y
 * semana), canal_endemico, features (tabla del modelo, particionada por año y semana) y
 * validacion_opendengue.
 */
public final class BatchApp {

    private BatchApp() {
    }

    public static void main(String[] args) {
        Map<String, String> opciones = leerOpciones(args);
        Rutas rutas = new Rutas(
                opciones.getOrDefault("raw", "hdfs://namenode:8020/raw"),
                opciones.getOrDefault("processed", "hdfs://namenode:8020/processed"));
        int entrenamientoHasta = Integer.parseInt(opciones.getOrDefault("entrenamiento-hasta", "2024"));

        SparkSession spark = SparkSession.builder().appName("kadi-batch").getOrCreate();
        spark.sparkContext().setLogLevel("WARN");
        System.out.printf("[kadi-batch] raw=%s processed=%s entrenamiento=2020-%d%n",
                rutas.raw(), rutas.processed(), entrenamientoHasta);

        Contexto ctx = new Contexto(spark, rutas, entrenamientoHasta);
        List<Etapa> etapas = List.of(
                new CasosSemanales(ctx),
                new AmbienteSemanal(ctx),
                new CanalEndemico(ctx),
                new Variables(ctx),
                new Validacion(ctx));
        try {
            for (Etapa etapa : etapas) {
                etapa.ejecutar();
            }
            System.out.println("[kadi-batch] listo");
        } finally {
            spark.stop();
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
