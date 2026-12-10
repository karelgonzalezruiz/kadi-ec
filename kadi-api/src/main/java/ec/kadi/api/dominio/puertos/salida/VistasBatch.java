package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Vistas batch que deja la capa de servicio (puerto de salida). */
public interface VistasBatch {

    Mono<String> provinciasGeoJson();

    Mono<Long> provincias();

    Flux<Semana> semanas(String enfermedad);

    Mono<Semana> ultimaSemanaDatos();

    Mono<Semana> ultimaSemanaPrediccion(String enfermedad, int horizonte);

    Flux<RiesgoProvincia> riesgo(String enfermedad, int horizonte, int anio, int semana);

    Flux<PuntoSerie> serieProvincia(String enfermedad, int horizonte, String codProvincia, int desde, int hasta);

    Flux<PuntoSerie> serieNacional(String enfermedad, int desde, int hasta);

    Flux<Metrica> metricas(String enfermedad);

    Flux<ModeloElegido> modelos();
}
