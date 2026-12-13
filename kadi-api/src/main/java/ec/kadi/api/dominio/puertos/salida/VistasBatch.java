package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.VectorSemana;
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

    /** Peso de cada variable en el modelo lineal: |coeficiente| × desviación estándar, normalizado para sumar 1. */
    Flux<ModeloElegido.Importancia> pesos(String enfermedad, int horizonte);

    Mono<ModeloLineal> modeloLineal(String enfermedad, int horizonte);

    Mono<VectorSemana> variables(String enfermedad, String codProvincia, int anio, int semana);

    /** Variables de la última semana con datos de la provincia. */
    Mono<VectorSemana> ultimasVariables(String enfermedad, String codProvincia);

    /** Probabilidad del ganador y etiqueta real de cada provincia y semana con etiqueta. */
    Flux<Curvas.Observacion> observaciones(String enfermedad, int horizonte);
}
