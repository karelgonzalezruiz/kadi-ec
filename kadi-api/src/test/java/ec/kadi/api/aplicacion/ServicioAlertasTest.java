package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.puertos.salida.ColaErrores;
import ec.kadi.api.dominio.puertos.salida.DifusorAlertas;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ServicioAlertasTest {

    private static final Instant AHORA = Instant.parse("2026-12-10T05:00:00Z");

    private final List<Alerta> guardadas = new ArrayList<>();
    private final List<Alerta> difundidas = new ArrayList<>();
    private int ultimoLimite;

    private final HistorialAlertas historial = new HistorialAlertas() {
        @Override
        public Mono<Alerta> guardar(Alerta alerta) {
            guardadas.add(alerta);
            return Mono.just(alerta);
        }

        @Override
        public Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite) {
            ultimoLimite = limite;
            return Flux.fromIterable(guardadas);
        }

        @Override
        public Mono<Long> total() {
            return Mono.just((long) guardadas.size());
        }

        @Override
        public Mono<Instant> ultima() {
            return Mono.empty();
        }
    };

    private final DifusorAlertas difusor = new DifusorAlertas() {
        @Override
        public void publicar(Alerta alerta) {
            difundidas.add(alerta);
        }

        @Override
        public Flux<Alerta> flujo() {
            return Flux.empty();
        }
    };

    private final List<String> rechazadas = new ArrayList<>();

    private final ColaErrores cola = (topico, mensaje, motivo) -> Mono.fromRunnable(() -> rechazadas.add(topico + ": " + motivo));

    private final ServicioAlertas servicio = new ServicioAlertas(historial, difusor, Clock.fixed(AHORA, ZoneOffset.UTC), cola);

    private static Alerta alerta(String enfermedad, double probabilidad, String nivel) {
        return new Alerta("Los Ríos", "12", 2024, 14, enfermedad, 3, probabilidad, nivel, 1,
                List.of("casos_lag1", "lluvia_lag3"), 187.0, "regresion_logistica", 0.6, "2026-12-10T04:59:59Z", null);
    }

    @Test
    void registraYDifundeUnaAlertaValida() {
        Alerta registrada = servicio.recibir(alerta("dengue", 0.82, "alto")).block();

        assertEquals(AHORA, registrada.recibida());
        assertEquals(1, guardadas.size());
        assertEquals(List.of(registrada), difundidas);
    }

    @Test
    void descartaAlertasInvalidasSinGuardarlas() {
        assertNull(servicio.recibir(alerta("zika", 0.82, "alto")).block());
        assertNull(servicio.recibir(alerta("dengue", 1.5, "alto")).block());
        assertNull(servicio.recibir(alerta("dengue", 0.5, "critico")).block());

        assertTrue(guardadas.isEmpty());
        assertTrue(difundidas.isEmpty());
        assertEquals(3, rechazadas.size(), "las tres van a la dead letter queue");
        assertTrue(rechazadas.get(0).startsWith("alertas-riesgo: "));
    }

    @Test
    void mandaALaColaDeErroresLoQueNoSePuedeLeer() {
        servicio.rechazar("{no es json", "JSON ilegible").block();
        assertEquals(List.of("alertas-riesgo: JSON ilegible"), rechazadas);
    }

    @Test
    void limitaElTamanoDelHistorial() {
        servicio.recientes(null, null, 10_000).blockLast();
        assertEquals(ServicioAlertas.LIMITE_MAXIMO, ultimoLimite);

        assertThrows(IllegalArgumentException.class, () -> servicio.recientes(null, null, 0));
        assertThrows(IllegalArgumentException.class, () -> servicio.recientes("zika", null, 10));
    }
}
