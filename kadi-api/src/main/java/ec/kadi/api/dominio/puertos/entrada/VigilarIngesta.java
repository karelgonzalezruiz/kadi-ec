package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.ErrorIngesta;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Seguimiento de la calidad de la ingesta: los mensajes rechazados (puerto de entrada). */
public interface VigilarIngesta {

    Mono<ErrorIngesta> registrar(ErrorIngesta error);

    Flux<ErrorIngesta> recientes(int limite);

    Mono<Map<String, Long>> porTopico();
}
