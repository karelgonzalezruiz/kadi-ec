package ec.kadi.batch;

import ec.kadi.batch.fuentes.AguaSentinel1;
import ec.kadi.batch.fuentes.Calendario;
import ec.kadi.batch.fuentes.CasosMsp;
import ec.kadi.batch.fuentes.ClimaOpenMeteo;
import ec.kadi.batch.fuentes.FuenteSemanal;
import ec.kadi.batch.fuentes.LluviaChirps;
import ec.kadi.batch.fuentes.Poblacion;
import java.util.HashMap;
import java.util.Map;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;

/**
 * Estado compartido por las etapas: la sesión de Spark, las rutas, el último año de
 * entrenamiento y cada fuente leída una sola vez (queda en caché).
 */
public final class Contexto {

    private final SparkSession spark;
    private final Rutas rutas;
    private final int entrenamientoHasta;
    private final Map<String, Dataset<Row>> cache = new HashMap<>();

    public Contexto(SparkSession spark, Rutas rutas, int entrenamientoHasta) {
        this.spark = spark;
        this.rutas = rutas;
        this.entrenamientoHasta = entrenamientoHasta;
    }

    public SparkSession spark() {
        return spark;
    }

    public Rutas rutas() {
        return rutas;
    }

    /** Último año que se usa para entrenar y para calcular el canal endémico. */
    public int entrenamientoHasta() {
        return entrenamientoHasta;
    }

    public Dataset<Row> csv(String relativa) {
        return Csv.leer(spark, rutas.raw(relativa));
    }

    public boolean existeRaw(String relativa) {
        return Csv.existe(spark, rutas.raw(relativa));
    }

    public Dataset<Row> calendario() {
        return fuente(new Calendario());
    }

    public Dataset<Row> poblacion() {
        return fuente(new Poblacion());
    }

    public Dataset<Row> casos() {
        return fuente(new CasosMsp());
    }

    public Dataset<Row> clima() {
        return fuente(new ClimaOpenMeteo());
    }

    public Dataset<Row> lluvia() {
        return fuente(new LluviaChirps());
    }

    public Dataset<Row> agua() {
        return fuente(new AguaSentinel1());
    }

    /** Guarda un resultado intermedio para que otras etapas lo reutilicen. */
    public void guardar(String nombre, Dataset<Row> datos) {
        cache.put(nombre, datos.cache());
    }

    public Dataset<Row> obtener(String nombre) {
        Dataset<Row> datos = cache.get(nombre);
        if (datos == null) {
            throw new IllegalStateException("La etapa '" + nombre + "' todavía no se ejecutó");
        }
        return datos;
    }

    // sin computeIfAbsent: una fuente puede leer otras (los casos usan población y calendario)
    private Dataset<Row> fuente(FuenteSemanal fuente) {
        Dataset<Row> datos = cache.get(fuente.nombre());
        if (datos == null) {
            datos = fuente.leer(this).cache();
            cache.put(fuente.nombre(), datos);
        }
        return datos;
    }
}
