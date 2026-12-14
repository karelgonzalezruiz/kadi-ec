package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.ChatNoDisponible;
import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.MensajeEntrante;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Simulacion;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import ec.kadi.api.dominio.puertos.salida.Suscriptores;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;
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
            return "bloqueado".equals(chat) ? Mono.error(new ChatNoDisponible())
                    : Mono.fromRunnable(() -> enviados.add(chat + ": " + texto));
        }

        @Override
        public Flux<MensajeEntrante> recibir() {
            return Flux.empty();
        }
    };

    private final Set<String> lista = new ConcurrentSkipListSet<>();

    private final Suscriptores suscriptores = new Suscriptores() {
        @Override
        public Mono<Boolean> agregar(String chat) {
            return Mono.fromCallable(() -> lista.add(chat));
        }

        @Override
        public Mono<Boolean> quitar(String chat) {
            return Mono.fromCallable(() -> lista.remove(chat));
        }

        @Override
        public Flux<String> todos() {
            return Flux.defer(() -> Flux.fromIterable(List.copyOf(lista)));
        }
    };

    private List<Alerta> recientes = List.of();

    private ServicioAvisos servicio(Flux<Alerta> enVivo) {
        SeguirAlertas alertas = new SeguirAlertas() {
            @Override
            public Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite) {
                return Flux.fromIterable(recientes);
            }

            @Override
            public Flux<Alerta> enVivo() {
                return enVivo;
            }
        };
        ExplicarRiesgo sinDatos = new ExplicarRiesgo() {
            @Override
            public Mono<Explicacion> explicar(String enf, int h, String prov, Integer anio, Integer semana) {
                return Mono.empty();
            }

            @Override
            public Mono<Simulacion> simular(String enf, int h, String prov, Integer anio, Integer semana,
                                            ModeloLineal.Escenario escenario) {
                return Mono.empty();
            }
        };
        RedactarExplicacion sinExplicacion = (e, h, p, a, s) -> Mono.empty();
        ConsultarVigilancia consultas = (ConsultarVigilancia) java.lang.reflect.Proxy.newProxyInstance(
                ConsultarVigilancia.class.getClassLoader(), new Class<?>[] {ConsultarVigilancia.class},
                (proxy, metodo, argumentos) -> !"riesgo".equals(metodo.getName()) ? null
                        // dengue llega a la semana 48; la leptospirosis va una atrás, en la 47
                        : "dengue".equals(argumentos[0])
                        ? Flux.just(new RiesgoProvincia("09", "Guayas", "Costa", 2026, 48, (int) argumentos[1], 0.87, "alto", 1,
                                null, 667.0, 15.0, 76.0, 40.0, 5.0))
                        : Flux.just(new RiesgoProvincia("13", "Manabí", "Costa", 2026, 47, (int) argumentos[1], 0.2,
                                (int) argumentos[1] == 4 ? "medio" : "bajo", 1, null, 3.0, 0.2, 76.0, 40.0, 5.0)));
        return new ServicioAvisos(alertas, consultas, sinDatos, sinExplicacion, mensajeria, suscriptores, "123", 3,
                Duration.ZERO);
    }

    @Test
    void elRiesgoDiceLaSemanaDelPronosticoPeroNoHastaCuandoHayDatos() {
        String texto = servicio(Flux.empty()).responder("123", "/riesgo d").block();
        // la semana 48 de 2026 empieza el 29 de noviembre; el pronóstico a 3 semanas, el 20 de diciembre
        assertTrue(texto.startsWith("Dengue: riesgo de brote para la semana del 20 al 26 de diciembre de 2026\n\n"), texto);
        assertTrue(texto.contains("🔴 Guayas: riesgo alto"), texto);
        assertTrue(!texto.contains("datos") && !texto.contains("5 de diciembre"), texto);
    }

    @Test
    void lasDosEnfermedadesHablanDeLaMismaSemanaAunqueUnaVayaAtrasada() {
        String texto = servicio(Flux.empty()).responder("123", "/riesgo").block();
        // leptospirosis, con datos de la semana 47, usa el pronóstico a 4 semanas: también el 20 de diciembre
        assertTrue(texto.contains("Dengue: riesgo de brote para la semana del 20 al 26 de diciembre de 2026"), texto);
        assertTrue(texto.contains("Leptospirosis: riesgo de brote para la semana del 20 al 26 de diciembre de 2026"), texto);
        assertTrue(texto.contains("🟠 Manabí: riesgo medio"), texto);
    }

    @Test
    void sinAtrasoCadaEnfermedadUsaElHorizonteNormal() {
        java.time.LocalDate se48 = ec.kadi.api.dominio.Semana.inicioDe(2026, 48);
        java.time.LocalDate se47 = ec.kadi.api.dominio.Semana.inicioDe(2026, 47);
        java.time.LocalDate se46 = ec.kadi.api.dominio.Semana.inicioDe(2026, 46);
        assertEquals(3, Sincronia.horizonte(3, se48, se48));
        assertEquals(4, Sincronia.horizonte(3, se47, se48));
        // dos semanas de atraso: no hay modelo a 5 semanas, así que se queda en 3
        assertEquals(3, Sincronia.horizonte(3, se46, se48));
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
        // la semana 41 de 2026 va del 11 al 17 de octubre; el pronóstico a 3 semanas, del 1 al 7 de noviembre
        assertTrue(enviados.get(0).startsWith("123: 🔴 Dengue en Guayas: riesgo alto\n"), enviados.get(0));
        assertTrue(enviados.get(0).contains("para la semana del 1 al 7 de noviembre de 2026 (probabilidad 80 %)"));
        assertTrue(enviados.get(0).contains("Casos notificados del 11 al 17 de octubre de 2026: 120."));
        assertTrue(enviados.get(2).contains("Casos notificados del 15 al 21 de noviembre de 2026"));
    }

    @Test
    void avisaConCalmaCuandoElRiesgoSubeAMedio() {
        servicio(Flux.just(
                alerta("09", 40, 3, "bajo"),
                alerta("09", 41, 3, "medio"),  // sube: aviso suave
                alerta("09", 42, 3, "medio"),  // sigue igual: nada
                alerta("09", 43, 3, "alto"),   // sube: alerta
                alerta("09", 44, 3, "medio"))) // baja: nada
                .avisos().blockLast();

        assertEquals(2, enviados.size());
        // el mismo formato que /explica y la app: título y párrafo (aquí, sin redacción, el texto fijo)
        assertTrue(enviados.get(0).startsWith("123: 🟠 Dengue en Guayas: riesgo medio\nRiesgo medio de brote"), enviados.get(0));
        assertTrue(enviados.get(0).contains("Conviene reforzar la eliminación de criaderos"), enviados.get(0));
        assertTrue(enviados.get(1).startsWith("123: 🔴 Dengue en Guayas: riesgo alto\n"), enviados.get(1));
    }

    @Test
    void respondeLaAyudaYLosComandosDesconocidos() {
        ServicioAvisos s = servicio(Flux.empty());
        assertEquals(ServicioAvisos.AYUDA, s.responder("123", "/start").block());
        assertEquals(ServicioAvisos.AYUDA, s.responder("123", "/ayuda@kadi_alertas_bot").block());
        assertTrue(s.responder("123", "hola").block().startsWith("No entendí"));
        assertEquals("Dígame la provincia, por ejemplo: /explica Guayas (o /explica Guayas d para solo dengue)",
                s.responder("123", "/explica d").block());
        assertTrue(s.responder("123", "/riesgo Atlántida").block().startsWith("No encontré la provincia \"Atlántida\""));
        assertEquals("santo domingo de los tsachilas", ServicioAvisos.normalizar(" Santo Domingo de los Tsáchilas"));
    }

    @Test
    void lasAlertasDeLeptospirosisNoQuedanFueraAunqueHayaMuchasDeDengue() {
        recientes = new java.util.ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            recientes.add(new Alerta("Provincia " + i, "0" + i, 2026, 48, "dengue", 3, 0.99 - i / 100.0, "alto", i,
                    List.of(), 10.0, "regresion_logistica", 0.5, "2026-12-10T00:00:00Z", null));
        }
        // leptospirosis va una semana atrás: cuenta su alerta a 4 semanas, la que apunta a la misma semana que el dengue
        recientes.add(new Alerta("Manabí", "13", 2026, 47, "leptospirosis", 4, 0.51, "alto", 1,
                List.of(), 6.0, "regresion_logistica", 0.5, "2026-12-10T00:00:00Z", null));
        recientes.add(new Alerta("Esmeraldas", "08", 2026, 47, "leptospirosis", 3, 0.6, "alto", 1,
                List.of(), 6.0, "regresion_logistica", 0.5, "2026-12-10T00:00:00Z", null));

        String texto = servicio(Flux.empty()).responder("123", "/alertas").block();

        assertTrue(texto.contains("🔴 Leptospirosis en Manabí: riesgo alto\nRiesgo alto de brote para la semana del 20 al 26 de diciembre de 2026 (probabilidad 51 %)"), texto);
        assertTrue(!texto.contains("Esmeraldas"), texto);
        assertTrue(texto.contains("También en riesgo alto de dengue: Provincia 4, Provincia 5, Provincia 6, Provincia 7, Provincia 8."), texto);
        assertTrue(texto.length() < 4096, "cabe en un mensaje de Telegram");
    }

    @Test
    void cualquieraPuedeSuscribirseYCancelar() {
        ServicioAvisos s = servicio(Flux.empty());
        assertEquals(ServicioAvisos.SUSCRITO, s.responder("77", "/suscribir").block());
        assertEquals(ServicioAvisos.YA_SUSCRITO, s.responder("77", "/suscribir@kadi_alertas_bot").block());
        assertEquals(Set.of("77"), lista);
        assertEquals(ServicioAvisos.CANCELADO, s.responder("77", "/cancelar").block());
        assertEquals(ServicioAvisos.NO_SUSCRITO, s.responder("77", "/cancelar").block());
        // el chat de vigilancia los recibe siempre, por configuración
        assertEquals(ServicioAvisos.CHAT_VIGILANCIA, s.responder("123", "/cancelar").block());
        assertTrue(lista.isEmpty());
        assertTrue(ServicioAvisos.COMANDOS.keySet().containsAll(List.of("suscribir", "cancelar")));
    }

    @Test
    void elAvisoLlegaUnaVezACadaChatYQuienBloqueoElBotSaleDeLaLista() {
        lista.addAll(List.of("123", "77", "88", "bloqueado"));
        servicio(Flux.just(alerta("09", 40, 3, "bajo"), alerta("09", 41, 3, "alto"))).avisos().blockLast();

        assertEquals(List.of("123", "77", "88"), enviados.stream().map(e -> e.substring(0, e.indexOf(':'))).toList());
        assertEquals(Set.of("123", "77", "88"), lista);
    }
}
