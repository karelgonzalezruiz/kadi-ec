package ec.kadi.api.adaptadores.salida.postgres;

import ec.kadi.api.dominio.puertos.salida.Suscriptores;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Suscriptores en la tabla {@code suscriptor} (la crea {@code schema.sql} al arrancar). */
@Component
public class SuscriptoresPostgres implements Suscriptores {

    private final DatabaseClient db;

    public SuscriptoresPostgres(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Boolean> agregar(String chat) {
        return db.sql("INSERT INTO suscriptor (chat) VALUES (:chat) ON CONFLICT (chat) DO NOTHING")
                .bind("chat", chat).fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Boolean> quitar(String chat) {
        return db.sql("DELETE FROM suscriptor WHERE chat = :chat")
                .bind("chat", chat).fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Flux<String> todos() {
        return db.sql("SELECT chat FROM suscriptor ORDER BY desde")
                .map((fila, meta) -> fila.get("chat", String.class)).all();
    }
}
