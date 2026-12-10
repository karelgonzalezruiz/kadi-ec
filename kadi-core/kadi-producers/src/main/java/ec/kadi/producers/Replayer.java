package ec.kadi.producers;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.struct;
import static org.apache.spark.sql.functions.to_json;

import ec.kadi.common.Provincia;
import ec.kadi.common.Provincias;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/**
 * Reproductor de una fuente hacia su tópico (Template Method): el esqueleto lee la tabla de
 * /processed, filtra el rango de semanas, arma el JSON de cada mensaje con la provincia como
 * clave y los agrupa por semana. Cada subclase dice qué tabla lee y qué campos publica.
 */
public abstract class Replayer {

    /** Mensaje listo para enviar. */
    public record Mensaje(String topico, String clave, String valor) {
    }

    public abstract String topico();

    protected abstract String tabla();

    /** Filas de la tabla que se publican (por ejemplo, solo semanas con dato). */
    protected abstract Dataset<Row> filtrar(Dataset<Row> tabla);

    /** Campos del mensaje; la tabla ya trae {@code provincia} y {@code cod_prov}. */
    protected abstract Column[] campos();

    public final Map<Integer, List<Mensaje>> mensajesPorSemana(SparkSession spark, String processed,
                                                                int idxDesde, int idxHasta) {
        Dataset<Row> tabla = filtrar(spark.read().parquet(processed + "/" + tabla()))
                .filter(col("idx").between(idxDesde, idxHasta))
                .join(nombres(spark), "cod_provincia")
                .withColumn("cod_prov", col("cod_provincia"))
                .withColumn("semana_epi", col("semana"));
        Map<Integer, List<Mensaje>> porSemana = new TreeMap<>();
        for (Row r : tabla.select(col("idx"), col("cod_provincia"), to_json(struct(campos()))).collectAsList()) {
            porSemana.computeIfAbsent(r.getInt(0), k -> new ArrayList<>())
                    .add(new Mensaje(topico(), r.getString(1), r.getString(2)));
        }
        return porSemana;
    }

    private static Dataset<Row> nombres(SparkSession spark) {
        List<Row> filas = new ArrayList<>();
        for (Provincia p : Provincias.todas()) {
            filas.add(RowFactory.create(p.codigo(), p.nombre()));
        }
        StructType esquema = new StructType()
                .add("cod_provincia", DataTypes.StringType)
                .add("provincia", DataTypes.StringType);
        return spark.createDataFrame(filas, esquema);
    }
}
