package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.Redaccion;
import reactor.core.publisher.Mono;

/** Explicación de una predicción redactada en lenguaje natural (puerto de entrada). */
public interface RedactarExplicacion {

    Mono<Redaccion> redactar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana);
}
