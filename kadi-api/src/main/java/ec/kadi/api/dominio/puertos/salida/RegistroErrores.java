package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.ErrorIngesta;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Registro de los mensajes rechazados (puerto de salida). */
public interface RegistroErrores {

    Mono<ErrorIngesta> guardar(ErrorIngesta error);

    Flux<ErrorIngesta> recientes(int limite);

    /** Cantidad de rechazos por tópico de origen. */
    Mono<Map<String, Long>> porTopico();
}
