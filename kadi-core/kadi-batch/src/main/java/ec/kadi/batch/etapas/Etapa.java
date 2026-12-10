package ec.kadi.batch.etapas;

import static org.apache.spark.sql.functions.col;

import ec.kadi.batch.Contexto;
import java.util.Arrays;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.DataFrameWriter;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SaveMode;

/**
 * Esqueleto común de las etapas batch (Template Method): construir, validar y escribir
 * en /processed como Parquet. Las subclases solo definen qué construyen y qué revisan.
 */
public abstract class Etapa {

    protected static final String[] POR_SEMANA = {"anio", "semana"};
    protected static final String[] SIN_PARTICION = {};

    protected final Contexto ctx;

    protected Etapa(Contexto ctx) {
        this.ctx = ctx;
    }

    /** Nombre de la etapa y de su carpeta en /processed. */
    public abstract String nombre();

    protected abstract Dataset<Row> construir();

    /** Revisiones de calidad; lanza una excepción si el resultado no es aceptable. */
    protected void validar(Dataset<Row> datos) {
    }

    protected String[] particiones() {
        return POR_SEMANA;
    }

    public final Dataset<Row> ejecutar() {
        long inicio = System.currentTimeMillis();
        Dataset<Row> datos = construir();
        ctx.guardar(nombre(), datos);
        validar(datos);
        escribir(datos);
        long filas = datos.count();
        System.out.printf("[kadi-batch] %-16s %,8d filas -> %s (%.1f s)%n", nombre(), filas,
                ctx.rutas().processed(nombre()), (System.currentTimeMillis() - inicio) / 1000.0);
        return datos;
    }

    private void escribir(Dataset<Row> datos) {
        String[] particiones = particiones();
        DataFrameWriter<Row> writer;
        if (particiones.length == 0) {
            writer = datos.coalesce(1).write();
        } else {
            Column[] columnas = Arrays.stream(particiones).map(c -> col(c)).toArray(Column[]::new);
            writer = datos.repartition(columnas).write().partitionBy(particiones);
        }
        writer.mode(SaveMode.Overwrite).parquet(ctx.rutas().processed(nombre()));
    }

    protected static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new IllegalStateException("[" + mensaje + "]");
        }
    }
}
