package ec.kadi.api.dominio.puertos.entrada;

import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.Estado;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.ResumenAnual;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Consultas del dashboard sobre las vistas batch (puerto de entrada). */
public interface ConsultarVigilancia {

    /** Límites provinciales como FeatureCollection de GeoJSON, con sus datos básicos. */
    Mono<String> provinciasGeoJson();

    /** Semanas con datos de una enfermedad, en orden. */
    Flux<Semana> semanas(String enfermedad);

    /**
     * Riesgo de las 24 provincias en una semana, ordenado por ranking. Sin año y semana,
     * devuelve la última semana con predicción.
     */
    Flux<RiesgoProvincia> riesgo(String enfermedad, int horizonte, Integer anio, Integer semana);

    /**
     * Serie semanal de casos, umbral, lluvia y agua. Con {@code codProvincia} nulo es la serie
     * nacional. {@code desde} y {@code hasta} son claves año·100 + semana (nulas = sin límite).
     */
    Flux<PuntoSerie> serie(String enfermedad, int horizonte, String codProvincia, Integer desde, Integer hasta);

    /** Métricas de todos los modelos; con enfermedad nula, de las dos. */
    Flux<Metrica> metricas(String enfermedad);

    /** Modelos ganadores con su umbral e importancias. */
    Flux<ModeloElegido> modelos();

    /** Cuánto pesa cada variable en la regresión logística de producción, de mayor a menor; suman 1. */
    Flux<ModeloElegido.Importancia> pesos(String enfermedad, int horizonte);

    Mono<Estado> estado();

    /** Curvas ROC y precisión-recall del ganador en validación y prueba. */
    Mono<Curvas> curvas(String enfermedad, int horizonte);

    /** Casos nacionales por año (con enfermedad nula, de las dos). */
    Flux<ResumenAnual> resumen(String enfermedad);
}
