package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.MensajeEntrante;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ServicioAvisosTest {

    private static Alerta alerta(String prov, int semana, int h, String nivel) {
        return new Alerta("Guayas", prov, 2026, semana, "dengue", h, "alto".equals(nivel) ? 0.8 : 0.2, nivel, 1,
                List.of("lluvia_acum_4s"), 120.0, "regresion_logistica", 0.45, "2026-12-10T00:00:00Z", null);
    }

    private final List<String> enviados = new CopyOnWriteArrayList<>();

    private final Mensajeria mensajeria = new Mensajeria() {
        @Override
        public boolean activa() {
            return true;
        }

        @Override
        public Mono<Void> enviar(String chat, String texto) {
            return Mono.fromRunnable(() -> enviados.add(chat + ": " + texto));
        }

        @Override
        public Flux<MensajeEntrante> recibir() {
            return Flux.empty();
        }
    };

    private ServicioAvisos servicio(Flux<Alerta> enVivo) {
        SeguirAlertas alertas = new SeguirAlertas() {
            @Override
            public Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite) {
                return Flux.empty();
            }

            @Override
            public Flux<Alerta> enVivo() {
                return enVivo;
            }
        };
        RedactarExplicacion sinExplicacion = (e, h, p, a, s) -> Mono.empty();
        return new ServicioAvisos(alertas, null, sinExplicacion, mensajeria, "123", 3, Duration.ZERO);
    }

    @Test
    void avisaSoloCuandoLaProvinciaPasaAAlto() {
        servicio(Flux.just(
                alerta("09", 40, 3, "bajo"),
                alerta("09", 41, 3, "alto"),   // sube: aviso
                alerta("09", 42, 3, "alto"),   // sigue en alto: nada
                alerta("09", 42, 2, "alto"),   // otro horizonte: nada
                alerta("09", 43, 3, "medio"),
                alerta("09", 44, 3, "alto"),   // vuelve a subir: aviso
                alerta("13", 44, 3, "alto"),   // primera alerta de otra provincia: solo referencia
                alerta("13", 45, 3, "medio"),
                alerta("13", 46, 3, "alto")))  // sube: aviso
                .avisos().blockLast();

        assertEquals(3, enviados.size());
        assertTrue(enviados.get(2).contains("Semana 46"));
        assertTrue(enviados.get(0).startsWith("123: 🔴 KADI: riesgo ALTO de dengue en Guayas"));
        assertTrue(enviados.get(0).contains("Probabilidad 80 % (umbral 45 %)"));
    }

    @Test
    void respondeLaAyudaYLosComandosDesconocidos() {
        ServicioAvisos s = servicio(Flux.empty());
        assertEquals(ServicioAvisos.AYUDA, s.responder("/start").block());
        assertEquals(ServicioAvisos.AYUDA, s.responder("/ayuda@kadi_alertas_bot").block());
        assertTrue(s.responder("hola").block().startsWith("No entendí"));
        assertEquals("Indique la provincia, por ejemplo: /explica Guayas", s.responder("/explica dengue").block());
        assertEquals("santo domingo de los tsachilas", ServicioAvisos.normalizar(" Santo Domingo de los Tsáchilas"));
    }
}
