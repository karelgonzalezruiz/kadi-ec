package ec.kadi.api.adaptadores.salida.postgres;

import ec.kadi.api.dominio.puertos.salida.RedaccionesGuardadas;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Textos redactados en la tabla {@code redaccion} (la crea {@code schema.sql} al arrancar). Así sobreviven a un
 * reinicio de la API y el modelo de lenguaje no vuelve a redactar lo que ya redactó con los mismos datos.
 */
@Component
public class RedaccionesPostgres implements RedaccionesGuardadas {

    /** Los textos de semanas viejas ya no se piden: se borran pasado este tiempo. */
    private static final String VIGENCIA = "120 days";

    private final DatabaseClient db;

    public RedaccionesPostgres(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Guardada> buscar(String clave) {
        return db.sql("SELECT texto, modelo FROM redaccion WHERE clave = :clave")
                .bind("clave", clave)
                .map((fila, meta) -> new Guardada(fila.get("texto", String.class), fila.get("modelo", String.class)))
                .one();
    }

    @Override
    public Mono<Void> guardar(String clave, Guardada texto) {
        DatabaseClient.GenericExecuteSpec insertar = db.sql("""
                        INSERT INTO redaccion (clave, texto, modelo) VALUES (:clave, :texto, :modelo)
                        ON CONFLICT (clave) DO UPDATE SET texto = EXCLUDED.texto, modelo = EXCLUDED.modelo, creada = now()""")
                .bind("clave", clave).bind("texto", texto.texto());
        insertar = texto.modelo() == null ? insertar.bindNull("modelo", String.class) : insertar.bind("modelo", texto.modelo());
        return insertar.fetch().rowsUpdated()
                .then(db.sql("DELETE FROM redaccion WHERE creada < now() - interval '" + VIGENCIA + "'").fetch().rowsUpdated())
                .then();
    }
}
