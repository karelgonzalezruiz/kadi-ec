package ec.kadi.batch.fuentes;

import static org.apache.spark.sql.functions.col;

import ec.kadi.batch.Contexto;
import ec.kadi.common.Provincia;
import ec.kadi.common.Provincias;
import java.util.ArrayList;
import java.util.List;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.RowFactory;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/** Población, superficie y densidad por provincia (HDX COD-PS 2020), con su región natural. */
public final class Poblacion implements FuenteSemanal {

    @Override
    public String nombre() {
        return "poblacion";
    }

    @Override
    public Dataset<Row> leer(Contexto ctx) {
        Dataset<Row> csv = ctx.csv("poblacion/provincias.csv").select(
                col("cod_provincia"),
                col("provincia"),
                col("area_km2").cast("double").as("area_km2"),
                col("poblacion_2020").cast("long").as("poblacion"),
                col("densidad_hab_km2").cast("double").as("densidad_hab_km2"));
        return csv.join(regiones(ctx), "cod_provincia");
    }

    private static Dataset<Row> regiones(Contexto ctx) {
        List<Row> filas = new ArrayList<>();
        for (Provincia p : Provincias.todas()) {
            filas.add(RowFactory.create(p.codigo(), p.region().name().toLowerCase()));
        }
        StructType esquema = new StructType()
                .add("cod_provincia", DataTypes.StringType)
                .add("region", DataTypes.StringType);
        return ctx.spark().createDataFrame(filas, esquema);
    }

    /** Pares (provincia, vecina) para el rezago espacial. */
    public static Dataset<Row> vecinos(Contexto ctx) {
        List<Row> filas = new ArrayList<>();
        for (Provincia p : Provincias.todas()) {
            for (String v : Provincias.vecinosDe(p.codigo())) {
                filas.add(RowFactory.create(p.codigo(), v));
            }
        }
        StructType esquema = new StructType()
                .add("cod_provincia", DataTypes.StringType)
                .add("cod_vecino", DataTypes.StringType);
        return ctx.spark().createDataFrame(filas, esquema);
    }
}
