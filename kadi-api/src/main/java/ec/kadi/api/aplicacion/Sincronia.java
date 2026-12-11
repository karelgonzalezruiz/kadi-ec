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
public final class Sincronia {

    /** Horizonte normal del pronóstico; el de la enfermedad atrasada se alarga desde aquí. */
    public static final int HORIZONTE = 3;

    private Sincronia() {
    }

    /** Horizonte de una enfermedad cuyos datos llegan a {@code datos}, para alcanzar a la que llega a {@code referencia}. */
    public static int horizonte(int horizonte, LocalDate datos, LocalDate referencia) {
        long atraso = ChronoUnit.WEEKS.between(datos, referencia);
        int alineado = horizonte + (int) atraso;
        return atraso > 0 && Enfermedades.horizonteValido(alineado) ? alineado : horizonte;
    }

    /** Horizonte de cada enfermedad para su última semana con datos. */
    public static Mono<Map<String, Integer>> horizontes(ConsultarVigilancia consultas, int horizonte) {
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

    /**
     * Horizonte de una consulta: el pedido; si no se pidió horizonte ni semana, el que lleva la enfermedad
     * a la misma semana de pronóstico que la otra.
     */
    public static Mono<Integer> deConsulta(ConsultarVigilancia consultas, String enfermedad, Integer horizonte,
                                           Integer anio, Integer semana) {
        if (horizonte != null || anio != null || semana != null) {
            return Mono.just(horizonte != null ? horizonte : HORIZONTE);
        }
        return horizontes(consultas, HORIZONTE).map(h -> h.getOrDefault(enfermedad, HORIZONTE));
    }
}
