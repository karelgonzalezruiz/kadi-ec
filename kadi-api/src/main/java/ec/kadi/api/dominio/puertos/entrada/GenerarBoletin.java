package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.DocumentoPdf;
import reactor.core.publisher.Mono;

/** Boletín epidemiológico semanal en PDF (puerto de entrada). */
public interface GenerarBoletin {

    /** Boletín con las dos enfermedades; sin año y semana, el de la última semana con predicción. */
    Mono<DocumentoPdf> generar(Integer anio, Integer semana);
}
