package ec.kadi.api.adaptadores.salida.postgres;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Historial de alertas en la tabla {@code alerta} (la crea {@code schema.sql} al arrancar). */
@Component
public class HistorialAlertasPostgres implements HistorialAlertas {

    private static final String COLUMNAS = "recibida, generado, enfermedad, horizonte, cod_provincia, provincia, "
            + "anio, semana, probabilidad, nivel, ranking, factores, casos, modelo, umbral";

    private final DatabaseClient db;

    public HistorialAlertasPostgres(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Alerta> guardar(Alerta a) {
        DatabaseClient.GenericExecuteSpec insercion = db.sql("INSERT INTO alerta (" + COLUMNAS + ") VALUES "
                        + "(:recibida, :generado, :enfermedad, :horizonte, :cod, :provincia, :anio, :semana, "
                        + ":probabilidad, :nivel, :ranking, :factores, :casos, :modelo, :umbral)")
                .bind("recibida", a.recibida())
                .bind("enfermedad", a.enfermedad())
                .bind("horizonte", a.horizonteSemanas())
                .bind("cod", a.codProv())
                .bind("anio", a.anio())
                .bind("semana", a.semanaEpi())
                .bind("probabilidad", a.probabilidad())
                .bind("nivel", a.nivel())
                .bind("ranking", a.ranking())
                .bind("factores", a.factores().toArray(new String[0]));
        insercion = opcional(insercion, "generado", a.generado(), String.class);
        insercion = opcional(insercion, "provincia", a.provincia(), String.class);
        insercion = opcional(insercion, "casos", a.casosSemana(), Double.class);
        insercion = opcional(insercion, "modelo", a.modelo(), String.class);
        insercion = opcional(insercion, "umbral", a.umbral(), Double.class);
        return insercion.fetch().rowsUpdated().thenReturn(a);
    }

    @Override
    public Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite) {
        List<String> condiciones = new ArrayList<>();
        if (enfermedad != null) {
            condiciones.add("enfermedad = :e");
        }
        if (codProvincia != null) {
            condiciones.add("cod_provincia = :c");
        }
        String donde = condiciones.isEmpty() ? "" : " WHERE " + String.join(" AND ", condiciones);
        DatabaseClient.GenericExecuteSpec consulta = db.sql(
                "SELECT " + COLUMNAS + " FROM alerta" + donde + " ORDER BY id DESC LIMIT :limite")
                .bind("limite", limite);
        if (enfermedad != null) {
            consulta = consulta.bind("e", enfermedad);
        }
        if (codProvincia != null) {
            consulta = consulta.bind("c", codProvincia);
        }
        return consulta.map((row, meta) -> alerta(row)).all();
    }

    @Override
    public Mono<Long> total() {
        return db.sql("SELECT count(*) AS n FROM alerta").map((row, meta) -> row.get("n", Long.class)).one();
    }

    @Override
    public Mono<Instant> ultima() {
        return db.sql("SELECT recibida FROM alerta ORDER BY id DESC LIMIT 1")
                .map((row, meta) -> row.get("recibida", Instant.class))
                .one();
    }

    private static Alerta alerta(Row row) {
        String[] factores = row.get("factores", String[].class);
        return new Alerta(
                row.get("provincia", String.class),
                row.get("cod_provincia", String.class),
                row.get("anio", Integer.class),
                row.get("semana", Integer.class),
                row.get("enfermedad", String.class),
                row.get("horizonte", Integer.class),
                row.get("probabilidad", Double.class),
                row.get("nivel", String.class),
                row.get("ranking", Integer.class),
                factores == null ? List.of() : Arrays.asList(factores),
                row.get("casos", Double.class),
                row.get("modelo", String.class),
                row.get("umbral", Double.class),
                row.get("generado", String.class),
                row.get("recibida", Instant.class));
    }

    private static <T> DatabaseClient.GenericExecuteSpec opcional(DatabaseClient.GenericExecuteSpec spec,
                                                                  String nombre, T valor, Class<T> tipo) {
        return valor == null ? spec.bindNull(nombre, tipo) : spec.bind(nombre, valor);
    }
}
