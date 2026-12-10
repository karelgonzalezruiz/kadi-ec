package ec.kadi.batch;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.types.StructType;

/** Lectura de los CSV de la zona /raw. Todas las columnas llegan como texto y cada fuente las convierte. */
public final class Csv {

    private Csv() {
    }

    public static Dataset<Row> leer(SparkSession spark, String ruta) {
        return spark.read()
                .option("header", true)
                .option("encoding", "UTF-8")
                .csv(ruta);
    }

    public static boolean existe(SparkSession spark, String ruta) {
        try {
            FileSystem fs = FileSystem.get(URI.create(ruta), spark.sparkContext().hadoopConfiguration());
            return fs.exists(new Path(ruta));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Dataset<Row> vacio(SparkSession spark, StructType esquema) {
        return spark.createDataFrame(List.<Row>of(), esquema);
    }
}
