package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Boletin;
import ec.kadi.api.dominio.Comparacion;
import ec.kadi.api.dominio.DocumentoPdf;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.TextoBoletin;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.GenerarBoletin;
import ec.kadi.api.dominio.puertos.salida.GeneradorPdf;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Arma el boletín semanal con las dos enfermedades: para cada una, el riesgo de las 24
 * provincias, la serie nacional (para el gráfico y las comparaciones con la semana anterior y
 * con el año pasado), la confiabilidad del pronóstico y un análisis redactado y verificado por el
 * modelo de lenguaje.
 *
 * <p>Redactar es lo único que tarda (varios segundos por enfermedad), así que cada análisis se guarda
 * en memoria con sus hechos como clave: si los datos no cambian, el boletín sale al instante; si
 * cambian (semana nueva, gaceta corregida, modelo reentrenado), cambian los hechos y se redacta otra vez.
 */
public final class ServicioBoletin implements GenerarBoletin {

    static final int SEMANAS_EN_GRAFICO = 12;
    private static final int MAXIMO_EN_MEMORIA = 200;
    private static final Duration SIEMPRE = Duration.ofDays(365);
    /** La plantilla se usa si el modelo falla: se vuelve a intentar pasado este tiempo. */
    private static final Duration REINTENTO = Duration.ofMinutes(10);

    private final ConsultarVigilancia consultas;
    private final Redactor redactor;
    private final GeneradorPdf pdf;
    private final Clock reloj;
    private final int horizonte;
    private final Map<String, Mono<Redactor.Texto>> analisis = new ConcurrentHashMap<>();

    public ServicioBoletin(ConsultarVigilancia consultas, Redactor redactor, GeneradorPdf pdf, Clock reloj, int horizonte) {
        this.consultas = consultas;
        this.redactor = redactor;
        this.pdf = pdf;
        this.reloj = reloj;
        this.horizonte = horizonte;
    }

    @Override
    public Mono<DocumentoPdf> generar(Integer anio, Integer semana) {
        if ((anio == null) != (semana == null)) {
            return Mono.error(new IllegalArgumentException("Indique año y semana juntos, o ninguno para la última semana"));
        }
        Mono<Integer> clave = anio != null ? Mono.just(Semana.clave(anio, semana))
                : Flux.fromIterable(Enfermedades.TODAS)
                        .concatMap(e -> consultas.riesgo(e, horizonte, null, null).next())
                        .map(r -> Semana.clave(r.anio(), r.semana()))
                        .reduce(Math::max);
        return clave
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Todavía no hay predicciones")))
                .flatMap(c -> Flux.fromIterable(Enfermedades.TODAS)
                        .concatMap(e -> provincias(e, c).flatMap(p -> seccion(e, p, c)))
                        .collectList()
                        .filter(secciones -> !secciones.isEmpty())
                        .switchIfEmpty(Mono.error(new IllegalArgumentException(
                                "No hay predicciones para la semana " + c % 100 + " de " + c / 100)))
                        .zipWith(consultas.provinciasGeoJson())
                        .map(t -> new Boletin(c / 100, c % 100, horizonte, t.getT1(), t.getT2(), reloj.instant())))
                .flatMap(b -> Mono.fromCallable(() -> new DocumentoPdf(nombre(b), pdf.boletin(b)))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    /**
     * Riesgo de las provincias en la semana pedida; si la enfermedad todavía no tiene esa semana
     * (la leptospirosis suele ir una atrás), su última semana anterior.
     */
    private Mono<List<RiesgoProvincia>> provincias(String enfermedad, int clave) {
        return consultas.riesgo(enfermedad, horizonte, clave / 100, clave % 100).collectList()
                .filter(l -> !l.isEmpty())
                .switchIfEmpty(consultas.riesgo(enfermedad, horizonte, null, null).collectList()
                        .filter(l -> !l.isEmpty() && Semana.clave(l.get(0).anio(), l.get(0).semana()) <= clave));
    }

    /**
     * Sección de una enfermedad. Si sus datos van atrasados respecto de la semana del boletín, usa el
     * pronóstico con una semana más de horizonte, para que las dos apunten a la misma semana.
     */
    private Mono<Boletin.Seccion> seccion(String enfermedad, List<RiesgoProvincia> base, int clave) {
        int anio = base.get(0).anio();
        int semana = base.get(0).semana();
        int alineado = Sincronia.horizonte(horizonte, Semana.inicioDe(anio, semana), Semana.inicioDe(clave / 100, clave % 100));
        Mono<Map.Entry<Integer, List<RiesgoProvincia>>> elegido = alineado == horizonte
                ? Mono.just(Map.entry(horizonte, base))
                : consultas.riesgo(enfermedad, alineado, anio, semana).collectList()
                        .map(l -> l.isEmpty() ? Map.entry(horizonte, base) : Map.entry(alineado, l));
        return elegido.flatMap(e -> {
            int h = e.getKey();
            List<RiesgoProvincia> provincias = e.getValue();
            Mono<List<PuntoSerie>> serie = consultas.serie(enfermedad, h, null, Semana.clave(anio - 1, 1),
                    Semana.clave(anio, semana)).collectList();
            Mono<Optional<Metrica>> desempeno = consultas.metricas(enfermedad)
                    .filter(m -> m.horizonte() == h && m.ganador() && "prueba".equals(m.conjunto()))
                    .next().map(Optional::of).defaultIfEmpty(Optional.empty());
            return Mono.zip(serie, desempeno).flatMap(t -> {
                List<PuntoSerie> puntos = t.getT1();
                Boletin.Seccion borrador = new Boletin.Seccion(enfermedad, anio, semana, h, null, null, null, provincias,
                        puntos.subList(Math.max(0, puntos.size() - SEMANAS_EN_GRAFICO), puntos.size()),
                        Comparacion.de(puntos, anio, semana), t.getT2().orElse(null));
                return analisis(borrador)
                        .map(texto -> borrador.conResumen(texto.texto(), texto.fuente(), texto.modelo()));
            });
        });
    }

    /** El análisis ya redactado para esos hechos; si dos personas lo piden a la vez, se redacta una sola vez. */
    private Mono<Redactor.Texto> analisis(Boletin.Seccion borrador) {
        if (analisis.size() >= MAXIMO_EN_MEMORIA) {
            analisis.clear();
        }
        return analisis.computeIfAbsent(TextoBoletin.hechos(borrador), hechos -> redactor
                .redactar(TextoBoletin.SISTEMA, hechos, TextoBoletin.plantilla(borrador), TextoBoletin::comparaBien)
                .cache(t -> Redaccion.OLLAMA.equals(t.fuente()) ? SIEMPRE : REINTENTO, e -> Duration.ZERO, () -> Duration.ZERO));
    }

    static String nombre(Boletin b) {
        return String.format("kadi-boletin-%d-SE%02d.pdf", b.anio(), b.semana());
    }
}
