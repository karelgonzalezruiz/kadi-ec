package ec.kadi.api.dominio.puertos.salida;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Chats que pidieron recibir los avisos (puerto de salida). Solo se guarda el id del chat. */
public interface Suscriptores {

    /** Verdadero si el chat no estaba suscrito. */
    Mono<Boolean> agregar(String chat);

    /** Verdadero si el chat estaba suscrito. Borra su registro. */
    Mono<Boolean> quitar(String chat);

    Flux<String> todos();
}
