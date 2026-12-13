package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Estado;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.Niveles;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.ResumenAnual;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import ec.kadi.api.dominio.puertos.salida.VistasBatch;
import java.time.Instant;
import java.util.Optional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Casos de uso de consulta del dashboard. */
public final class ServicioConsultas implements ConsultarVigilancia {

    private static final int SIN_LIMITE_INFERIOR = 0;
    private static final int SIN_LIMITE_SUPERIOR = 999_999;

    private final VistasBatch vistas;
    private final HistorialAlertas historial;

    public ServicioConsultas(VistasBatch vistas, HistorialAlertas historial) {
        this.vistas = vistas;
        this.historial = historial;
    }

    @Override
    public Mono<String> provinciasGeoJson() {
        return vistas.provinciasGeoJson();
    }

    @Override
    public Flux<Semana> semanas(String enfermedad) {
        exigirEnfermedad(enfermedad);
        return vistas.semanas(enfermedad);
    }

    @Override
    public Flux<RiesgoProvincia> riesgo(String enfermedad, int horizonte, Integer anio, Integer semana) {
        exigirEnfermedad(enfermedad);
        exigirHorizonte(horizonte);
        if ((anio == null) != (semana == null)) {
            throw new IllegalArgumentException("Indique año y semana juntos, o ninguno para la última semana");
        }
        if (anio != null) {
            return vistas.riesgo(enfermedad, horizonte, anio, semana);
        }
        return vistas.ultimaSemanaPrediccion(enfermedad, horizonte)
                .flatMapMany(s -> vistas.riesgo(enfermedad, horizonte, s.anio(), s.semana()));
    }

    @Override
    public Flux<PuntoSerie> serie(String enfermedad, int horizonte, String codProvincia, Integer desde, Integer hasta) {
        exigirEnfermedad(enfermedad);
        exigirHorizonte(horizonte);
        int d = desde == null ? SIN_LIMITE_INFERIOR : desde;
        int h = hasta == null ? SIN_LIMITE_SUPERIOR : hasta;
        if (d > h) {
            throw new IllegalArgumentException("'desde' es posterior a 'hasta'");
        }
        return codProvincia == null
                ? vistas.serieNacional(enfermedad, d, h)
                : vistas.serieProvincia(enfermedad, horizonte, codProvincia, d, h);
    }

    @Override
    public Flux<Metrica> metricas(String enfermedad) {
        if (enfermedad != null) {
            exigirEnfermedad(enfermedad);
        }
        return vistas.metricas(enfermedad);
    }

    @Override
    public Flux<ModeloElegido> modelos() {
        return vistas.modelos();
    }

    @Override
    public Flux<ModeloElegido.Importancia> pesos(String enfermedad, int horizonte) {
        exigirEnfermedad(enfermedad);
        exigirHorizonte(horizonte);
        return vistas.pesos(enfermedad, horizonte);
    }

    @Override
    public Mono<Estado> estado() {
        return Mono.zip(
                        vistas.ultimaSemanaDatos().map(Optional::of).defaultIfEmpty(Optional.empty()),
                        vistas.ultimaSemanaPrediccion("dengue", 3).map(Optional::of).defaultIfEmpty(Optional.empty()),
                        vistas.provincias(),
                        historial.total(),
                        historial.ultima().map(Optional::of).defaultIfEmpty(Optional.<Instant>empty()))
                .map(t -> new Estado(t.getT1().orElse(null), t.getT2().orElse(null), t.getT3(), t.getT4(),
                        t.getT5().orElse(null)));
    }

    @Override
    public Mono<Curvas> curvas(String enfermedad, int horizonte) {
        exigirEnfermedad(enfermedad);
        exigirHorizonte(horizonte);
        Mono<Optional<ModeloElegido>> elegido = vistas.modelos()
                .filter(m -> m.enfermedad().equals(enfermedad) && m.horizonte() == horizonte)
                .next().map(Optional::of).defaultIfEmpty(Optional.empty());
        return Mono.zip(elegido, vistas.observaciones(enfermedad, horizonte).collectList())
                .map(t -> Curvas.de(enfermedad, horizonte,
                        t.getT1().map(ModeloElegido::modelo).orElse(null),
                        Niveles.MEDIO,
                        t.getT2()));
    }

    @Override
    public Flux<ResumenAnual> resumen(String enfermedad) {
        if (enfermedad != null) {
            exigirEnfermedad(enfermedad);
        }
        return Flux.fromIterable(enfermedad == null ? Enfermedades.TODAS : java.util.List.of(enfermedad))
                .concatMap(e -> vistas.serieNacional(e, SIN_LIMITE_INFERIOR, SIN_LIMITE_SUPERIOR).collectList()
                        .flatMapIterable(serie -> ResumenAnual.desde(e, serie)));
    }

    private static void exigirEnfermedad(String enfermedad) {
        if (!Enfermedades.esValida(enfermedad)) {
            throw new IllegalArgumentException("Enfermedad desconocida: " + enfermedad + " (use " + Enfermedades.TODAS + ")");
        }
    }

    private static void exigirHorizonte(int horizonte) {
        if (!Enfermedades.horizonteValido(horizonte)) {
            throw new IllegalArgumentException("Horizonte inválido: " + horizonte + " (use " + Enfermedades.HORIZONTES + ")");
        }
    }
}
