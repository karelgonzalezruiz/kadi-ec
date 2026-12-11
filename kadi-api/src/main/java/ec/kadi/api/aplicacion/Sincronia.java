package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Hace que las dos enfermedades hablen de la misma semana de pronóstico. El MSP a veces publica la
 * gaceta de una enfermedad una semana después que la otra; a la que va atrasada se le suma esa
 * semana al horizonte (3 pasa a 4), siempre que ese horizonte exista. Si van parejas, no cambia nada.
 */
final class Sincronia {

    private Sincronia() {
    }

    /** Horizonte de una enfermedad cuyos datos llegan a {@code datos}, para alcanzar a la que llega a {@code referencia}. */
    static int horizonte(int horizonte, LocalDate datos, LocalDate referencia) {
        long atraso = ChronoUnit.WEEKS.between(datos, referencia);
        int alineado = horizonte + (int) atraso;
        return atraso > 0 && Enfermedades.horizonteValido(alineado) ? alineado : horizonte;
    }

    /** Horizonte de cada enfermedad para su última semana con datos. */
    static Mono<Map<String, Integer>> horizontes(ConsultarVigilancia consultas, int horizonte) {
        return Flux.fromIterable(Enfermedades.TODAS)
                .concatMap(e -> consultas.riesgo(e, horizonte, null, null).next()
                        .map(r -> Map.entry(e, Semana.inicioDe(r.anio(), r.semana()))))
                .collectList()
                .map(ultimas -> {
                    LocalDate referencia = ultimas.stream().map(Map.Entry::getValue).max(LocalDate::compareTo).orElse(null);
                    Map<String, Integer> h = new LinkedHashMap<>();
                    Enfermedades.TODAS.forEach(e -> h.put(e, horizonte));
                    ultimas.forEach(u -> h.put(u.getKey(), horizonte(horizonte, u.getValue(), referencia)));
                    return h;
                });
    }
}
