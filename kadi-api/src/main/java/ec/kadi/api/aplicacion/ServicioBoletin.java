package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Boletin;
import ec.kadi.api.dominio.DocumentoPdf;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.TextoBoletin;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.GenerarBoletin;
import ec.kadi.api.dominio.puertos.salida.GeneradorPdf;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Arma el boletín semanal: riesgo de las 24 provincias, serie nacional de las últimas
 * semanas, desempeño del modelo y un resumen redactado (y verificado) por el modelo de lenguaje.
 */
public final class ServicioBoletin implements GenerarBoletin {

    static final int SEMANAS_EN_GRAFICO = 12;

    private final ConsultarVigilancia consultas;
    private final Redactor redactor;
    private final GeneradorPdf pdf;
    private final Clock reloj;
    private final int horizonte;

    public ServicioBoletin(ConsultarVigilancia consultas, Redactor redactor, GeneradorPdf pdf, Clock reloj, int horizonte) {
        this.consultas = consultas;
        this.redactor = redactor;
        this.pdf = pdf;
        this.reloj = reloj;
        this.horizonte = horizonte;
    }

    @Override
    public Mono<DocumentoPdf> generar(String enfermedad, Integer anio, Integer semana) {
        if (!Enfermedades.esValida(enfermedad)) {
            return Mono.error(new IllegalArgumentException("Enfermedad desconocida: " + enfermedad));
        }
        if ((anio == null) != (semana == null)) {
            return Mono.error(new IllegalArgumentException("Indique año y semana juntos, o ninguno para la última semana"));
        }
        return consultas.riesgo(enfermedad, horizonte, anio, semana).collectList()
                .filter(lista -> !lista.isEmpty())
                .switchIfEmpty(Mono.error(new IllegalArgumentException("No hay predicciones de " + enfermedad
                        + (anio == null ? "" : " en la semana " + semana + " de " + anio))))
                .flatMap(provincias -> armar(enfermedad, provincias))
                .flatMap(b -> Mono.fromCallable(() -> new DocumentoPdf(nombre(b), pdf.boletin(b)))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    private Mono<Boletin> armar(String enfermedad, List<RiesgoProvincia> provincias) {
        int anio = provincias.get(0).anio();
        int semana = provincias.get(0).semana();
        return consultas.semanas(enfermedad).collectList().flatMap(semanas -> {
            int i = indice(semanas, anio, semana);
            Semana actual = i < 0 ? null : semanas.get(i);
            int desde = i < 0 ? Semana.clave(anio, Math.max(1, semana - SEMANAS_EN_GRAFICO + 1))
                    : clave(semanas.get(Math.max(0, i - SEMANAS_EN_GRAFICO + 1)));
            Mono<List<PuntoSerie>> serie = consultas.serie(enfermedad, horizonte, null, desde, Semana.clave(anio, semana))
                    .collectList();
            Mono<Optional<Metrica>> desempeno = consultas.metricas(enfermedad)
                    .filter(m -> m.horizonte() == horizonte && m.ganador() && "prueba".equals(m.conjunto()))
                    .next().map(Optional::of).defaultIfEmpty(Optional.empty());
            return Mono.zip(serie, desempeno, consultas.provinciasGeoJson()).flatMap(t -> {
                Boletin borrador = new Boletin(enfermedad, horizonte, anio, semana,
                        actual == null ? null : actual.inicio(), actual == null ? null : actual.fin(),
                        null, null, null, provincias, t.getT1(), t.getT3(), t.getT2().orElse(null), reloj.instant());
                return redactor.redactar(TextoBoletin.SISTEMA, TextoBoletin.hechos(borrador), TextoBoletin.plantilla(borrador))
                        .map(texto -> new Boletin(enfermedad, horizonte, anio, semana, borrador.inicio(), borrador.fin(),
                                texto.texto(), texto.fuente(), texto.modelo(), provincias, borrador.serie(),
                                borrador.geojson(), borrador.desempeno(), borrador.generado()));
            });
        });
    }

    private static int indice(List<Semana> semanas, int anio, int semana) {
        for (int i = 0; i < semanas.size(); i++) {
            if (semanas.get(i).anio() == anio && semanas.get(i).semana() == semana) {
                return i;
            }
        }
        return -1;
    }

    private static int clave(Semana s) {
        return Semana.clave(s.anio(), s.semana());
    }

    static String nombre(Boletin b) {
        return String.format("kadi-boletin-%s-%d-SE%02d.pdf", b.enfermedad(), b.anio(), b.semana());
    }
}
