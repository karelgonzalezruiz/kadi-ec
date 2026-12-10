package ec.kadi.api.adaptadores.salida.postgres;

import ec.kadi.api.dominio.ErrorIngesta;
import ec.kadi.api.dominio.puertos.salida.RegistroErrores;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Mensajes rechazados en la tabla {@code ingesta_error}. */
@Component
public class RegistroErroresPostgres implements RegistroErrores {

    private final DatabaseClient db;

    public RegistroErroresPostgres(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<ErrorIngesta> guardar(ErrorIngesta e) {
        DatabaseClient.GenericExecuteSpec spec = db.sql("INSERT INTO ingesta_error "
                        + "(recibido, detectado, origen, topico, motivo, mensaje) "
                        + "VALUES (:recibido, :detectado, :origen, :topico, :motivo, :mensaje)")
                .bind("recibido", e.recibido())
                .bind("motivo", e.motivo());
        spec = e.detectado() == null ? spec.bindNull("detectado", String.class) : spec.bind("detectado", e.detectado());
        spec = e.origen() == null ? spec.bindNull("origen", String.class) : spec.bind("origen", e.origen());
        spec = e.topico() == null ? spec.bindNull("topico", String.class) : spec.bind("topico", e.topico());
        spec = e.mensaje() == null ? spec.bindNull("mensaje", String.class) : spec.bind("mensaje", e.mensaje());
        return spec.fetch().rowsUpdated().thenReturn(e);
    }

    @Override
    public Flux<ErrorIngesta> recientes(int limite) {
        return db.sql("SELECT topico, mensaje, motivo, origen, detectado, recibido FROM ingesta_error "
                        + "ORDER BY id DESC LIMIT :limite")
                .bind("limite", limite)
                .map((row, meta) -> new ErrorIngesta(row.get("topico", String.class), row.get("mensaje", String.class),
                        row.get("motivo", String.class), row.get("origen", String.class),
                        row.get("detectado", String.class), row.get("recibido", Instant.class)))
                .all();
    }

    @Override
    public Mono<Map<String, Long>> porTopico() {
        return db.sql("SELECT coalesce(topico, 'desconocido') AS topico, count(*) AS n FROM ingesta_error GROUP BY 1")
                .map((row, meta) -> Map.entry(row.get("topico", String.class), row.get("n", Long.class)))
                .all()
                .collectMap(Map.Entry::getKey, Map.Entry::getValue, TreeMap::new);
    }
}
