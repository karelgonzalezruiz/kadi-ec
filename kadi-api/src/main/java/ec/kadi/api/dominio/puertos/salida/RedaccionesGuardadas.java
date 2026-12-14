package ec.kadi.api.dominio.puertos.salida;

import reactor.core.publisher.Mono;

/**
 * Textos que el modelo de lenguaje ya redactó y pasaron la verificación (puerto de salida). La clave es la huella
 * del modelo, sus instrucciones y los hechos: si cambia cualquiera de los tres, la clave es otra y se redacta de nuevo.
 */
public interface RedaccionesGuardadas {

    record Guardada(String texto, String modelo) {
    }

    /** Sin guardar nada: cada texto vive solo en la memoria del proceso. */
    RedaccionesGuardadas NINGUNA = new RedaccionesGuardadas() {
        @Override
        public Mono<Guardada> buscar(String clave) {
            return Mono.empty();
        }

        @Override
        public Mono<Void> guardar(String clave, Guardada texto) {
            return Mono.empty();
        }
    };

    Mono<Guardada> buscar(String clave);

    Mono<Void> guardar(String clave, Guardada texto);
}
