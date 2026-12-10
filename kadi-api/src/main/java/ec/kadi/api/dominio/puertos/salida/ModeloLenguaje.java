package ec.kadi.api.dominio.puertos.salida;

import reactor.core.publisher.Mono;

/** Modelo de lenguaje local que redacta textos (puerto de salida). */
public interface ModeloLenguaje {

    /** Nombre del modelo, para informar quién redactó. */
    String nombre();

    /** Respuesta del modelo a un mensaje de sistema y uno de usuario, con temperatura 0. */
    Mono<String> completar(String sistema, String usuario);
}
