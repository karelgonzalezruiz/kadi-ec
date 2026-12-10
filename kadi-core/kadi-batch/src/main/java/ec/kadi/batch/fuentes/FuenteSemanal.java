package ec.kadi.batch.fuentes;

import ec.kadi.batch.Contexto;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Adaptador de una fuente de datos al esquema común del proyecto.
 *
 * <p>Cada fuente llega con su propio formato (gacetas acumuladas, clima diario, lluvia
 * semanal, porcentajes de agua) y se entrega con las columnas {@code cod_provincia},
 * {@code anio} y {@code semana}, más sus variables.
 */
public interface FuenteSemanal {

    String nombre();

    Dataset<Row> leer(Contexto ctx);
}
