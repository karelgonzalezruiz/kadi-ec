package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.Simulacion;
import reactor.core.publisher.Mono;

/** Explicación de una predicción y simulador de escenarios (puerto de entrada). */
public interface ExplicarRiesgo {

    /** Sin año y semana, usa la última semana con datos de la provincia. */
    Mono<Explicacion> explicar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana);

    Mono<Simulacion> simular(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana,
                             ModeloLineal.Escenario escenario);
}
