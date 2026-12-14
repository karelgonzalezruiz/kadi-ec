package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.Estado;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.ResumenAnual;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.chat.ContextoChat;
import ec.kadi.api.dominio.chat.Herramienta;
import ec.kadi.api.dominio.chat.LlamadaHerramienta;
import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ServicioAnalistaTest {

    /** Modelo de lenguaje con respuestas en guion; guarda lo que recibió. */
    static final class Guion implements ModeloLenguaje {
        final Deque<MensajeChat> respuestas = new ArrayDeque<>();
        final List<List<MensajeChat>> recibidos = new ArrayList<>();

        @Override
        public String nombre() {
            return "falso";
        }

        @Override
        public Mono<String> completar(String sistema, String usuario) {
            return Mono.empty();
        }

        @Override
        public Mono<MensajeChat> conversar(List<MensajeChat> mensajes, List<Herramienta> herramientas) {
            recibidos.add(List.copyOf(mensajes));
            // si se acaban las respuestas, el modelo repite la última (insiste)
            return Mono.just(respuestas.size() > 1 ? respuestas.removeFirst() : respuestas.getFirst());
        }
    }

    static final ConsultarVigilancia CONSULTAS = new ConsultarVigilancia() {
        @Override
        public Mono<String> provinciasGeoJson() {
            return Mono.just("{}");
        }

        @Override
        public Flux<Semana> semanas(String enfermedad) {
            return Flux.empty();
        }

        @Override
        public Flux<RiesgoProvincia> riesgo(String enfermedad, int horizonte, Integer anio, Integer semana) {
            if ("leptospirosis".equals(enfermedad)) {
                // va una semana atrás del dengue
                return Flux.just(new RiesgoProvincia("13", "Manabí", "costa", 2026, 44, horizonte, 0.3, "medio", 1, null,
                        4.0, 0.2, 95.0, 80.0, 1.2));
            }
            return Flux.just(
                    new RiesgoProvincia("09", "Guayas", "costa", 2026, 45, 3, 0.724, "alto", 1, null, 120.0, 2.6, 95.0, 80.0, 1.2),
                    new RiesgoProvincia("23", "Santo Domingo de los Tsáchilas", "costa", 2026, 45, 3, 0.41, "medio", 2, null,
                            30.0, 6.1, 20.0, 60.0, 0.5));
        }

        @Override
        public Flux<PuntoSerie> serie(String enfermedad, int horizonte, String codProvincia, Integer desde, Integer hasta) {
            return Flux.empty();
        }

        @Override
        public Flux<Metrica> metricas(String enfermedad) {
            return Flux.empty();
        }

        @Override
        public Flux<ModeloElegido> modelos() {
            return Flux.empty();
        }

        @Override
        public Flux<ModeloElegido.Importancia> pesos(String enfermedad, int horizonte) {
            return Flux.empty();
        }

        @Override
        public Mono<Estado> estado() {
            return Mono.empty();
        }

        @Override
        public Mono<Curvas> curvas(String enfermedad, int horizonte) {
            return Mono.empty();
        }

        @Override
        public Flux<ResumenAnual> resumen(String enfermedad) {
            return Flux.empty();
        }
    };

    private static MensajeChat pide(String herramienta, Map<String, Object> argumentos) {
        return new MensajeChat("assistant", "", List.of(new LlamadaHerramienta(herramienta, argumentos)), null);
    }

    private final Guion modelo = new Guion();
    private final ServicioAnalista analista = new ServicioAnalista(modelo, CONSULTAS, null, null, 3);

    @Test
    void consultaLaHerramientaYVerificaLasCifras() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Guayas encabeza el riesgo de dengue con 72,4 % de probabilidad."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Qué provincia tiene más riesgo?"))).block();

        assertTrue(r.verificada());
        assertEquals(List.of("riesgo_provincias"), r.herramientas());
        List<MensajeChat> segundo = modelo.recibidos.get(1);
        MensajeChat resultado = segundo.get(segundo.size() - 1);
        assertEquals("tool", resultado.rol());
        assertTrue(resultado.contenido().startsWith("Riesgo de brote de dengue a 3 semanas, para la semana del 29 de noviembre al 5 de diciembre de 2026, con datos de la semana 45 de 2026"), resultado.contenido());
        assertTrue(resultado.contenido().contains("1. Guayas (Costa): riesgo alto, 72,4 %, casos notificados en la semana 45: 120"));
        // la pregunta no dice la enfermedad: también trae leptospirosis
        assertTrue(resultado.contenido().contains("Riesgo de brote de leptospirosis a 4 semanas"), resultado.contenido());
    }

    @Test
    void pideReescribirSiInventaUnaCifraYNoLaEntregaSiInsiste() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene 900 casos."));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene unos 900 casos."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Cuántos casos hay en Guayas?"))).block();

        assertEquals(ServicioAnalista.SIN_VERIFICAR, r.respuesta());
        List<MensajeChat> tercero = modelo.recibidos.get(2);
        assertEquals(ServicioAnalista.REESCRIBIR, tercero.get(tercero.size() - 1).contenido());
    }

    @Test
    void quitaSoloLasFrasesConCifrasInventadas() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("- Guayas: riesgo alto, 72,4 %.\n- Santa Elena: riesgo bajo, 26,9 %."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Qué provincia tiene más riesgo?"))).block();

        assertEquals("- Guayas: riesgo alto, 72,4 %.", r.respuesta());
        assertTrue(r.verificada());
    }

    @Test
    void noAceptaGeneralizacionesPorZona() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Todas las provincias del norte tienen riesgo alto o medio."));
        modelo.respuestas.add(MensajeChat.asistente("El norte tiene riesgo alto."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Qué provincia tiene más riesgo?"))).block();

        assertFalse(r.verificada());
        List<MensajeChat> tercero = modelo.recibidos.get(2);
        assertEquals(ServicioAnalista.REESCRIBIR_GENERAL, tercero.get(tercero.size() - 1).contenido());
        String datos = tercero.stream().filter(m -> "tool".equals(m.rol())).findFirst().orElseThrow().contenido();
        assertTrue(datos.contains("En riesgo alto (1): Guayas (120 casos).\nEn riesgo medio (1): Santo Domingo de los Tsáchilas"), datos);
        assertTrue(datos.contains("En riesgo bajo (0): ninguna."), datos);
    }

    @Test
    void aceptaLaReescrituraCorrecta() {
        modelo.respuestas.add(MensajeChat.asistente("Hay 5 provincias en alerta."));
        modelo.respuestas.add(MensajeChat.asistente("No tengo ese dato sin consultar las herramientas."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Cuántas provincias en alerta?"))).block();

        assertTrue(r.verificada());
        assertEquals("No tengo ese dato sin consultar las herramientas.", r.respuesta());
    }

    @Test
    void sinHorizontePedidoLlevaLasDosEnfermedadesALaMismaSemana() {
        String lepto = analista.ejecutar(new LlamadaHerramienta("riesgo_provincias", Map.of("enfermedad", "leptospirosis")))
                .block();
        assertTrue(lepto.startsWith("Riesgo de brote de leptospirosis a 4 semanas, para la semana del 29 de noviembre al 5 de diciembre de 2026"), lepto);
        String dengue = analista.ejecutar(new LlamadaHerramienta("riesgo_provincias", Map.of("enfermedad", "dengue"))).block();
        assertTrue(dengue.startsWith("Riesgo de brote de dengue a 3 semanas, para la semana del 29 de noviembre al 5 de diciembre de 2026"), dengue);
        String pedido = analista.ejecutar(new LlamadaHerramienta("riesgo_provincias",
                Map.of("enfermedad", "leptospirosis", "horizonte", 2))).block();
        assertTrue(pedido.startsWith("Riesgo de brote de leptospirosis a 2 semanas"), pedido);
    }

    @Test
    void laApiAlineaSoloCuandoNoSePideHorizonteNiSemana() {
        assertEquals(4, Sincronia.deConsulta(CONSULTAS, "leptospirosis", null, null, null).block());
        assertEquals(3, Sincronia.deConsulta(CONSULTAS, "dengue", null, null, null).block());
        assertEquals(2, Sincronia.deConsulta(CONSULTAS, "leptospirosis", 2, null, null).block());
        assertEquals(3, Sincronia.deConsulta(CONSULTAS, "leptospirosis", null, 2026, 40).block());
    }

    /** Contenido del primer resultado de herramienta que recibió el modelo en su segunda llamada. */
    private String primerResultado() {
        return modelo.recibidos.get(1).stream().filter(m -> "tool".equals(m.rol())).findFirst().orElseThrow().contenido();
    }

    @Test
    void reconoceLaEnfermedadAunqueEsteMalEscrita() {
        assertEquals(List.of("leptospirosis"), ServicioAnalista.enfermedadesEn("¿Riesgo alto de liptospirosis?"));
        assertEquals(List.of("leptospirosis"), ServicioAnalista.enfermedadesEn("y la lepto?"));
        assertEquals(List.of("dengue"), ServicioAnalista.enfermedadesEn("DENGUE en Guayas"));
        assertEquals(List.of("dengue", "leptospirosis"), ServicioAnalista.enfermedadesEn("compara dengue y leptospirosis"));
        assertEquals(List.of(), ServicioAnalista.enfermedadesEn("¿Cuál es el riesgo en Los Ríos?"));
    }

    @Test
    void laEnfermedadDeLaPreguntaGanaALaQuePideElModelo() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Manabí tiene riesgo medio de leptospirosis."));

        analista.responder(List.of(MensajeChat.usuario("¿Qué provincias tienen riesgo de liptospirosis?"))).block();

        assertTrue(primerResultado().startsWith("Riesgo de brote de leptospirosis"), primerResultado());
        assertFalse(primerResultado().contains("dengue"), primerResultado());
    }

    @Test
    void usaLaEnfermedadDelDashboardSiLaPreguntaNoLaDice() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Manabí tiene riesgo medio de leptospirosis."));

        analista.responder(List.of(MensajeChat.usuario("¿Qué provincias tienen riesgo alto?")),
                new ContextoChat("leptospirosis", "13")).block();

        assertTrue(primerResultado().startsWith("Riesgo de brote de leptospirosis"), primerResultado());
        String sistema = modelo.recibidos.get(0).get(0).contenido();
        assertTrue(sistema.contains("Esta pregunta es sobre leptospirosis"), sistema);
    }

    @Test
    void laPreguntaDeSeguimientoHeredaLaEnfermedad() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Manabí tiene riesgo medio."));

        analista.responder(List.of(MensajeChat.usuario("¿Cómo está la leptospirosis?"),
                MensajeChat.asistente("Manabí tiene riesgo medio."), MensajeChat.usuario("¿Y en Guayas?"))).block();

        assertTrue(primerResultado().startsWith("Riesgo de brote de leptospirosis"), primerResultado());
    }

    @Test
    void rechazaCifrasDeLaOtraEnfermedad() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of()));
        modelo.respuestas.add(MensajeChat.asistente("La leptospirosis en Guayas tiene 72,4 % de probabilidad."));
        modelo.respuestas.add(MensajeChat.asistente("La leptospirosis en Guayas tiene 72,4 % de probabilidad."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Cómo está Guayas?"))).block();

        assertEquals(ServicioAnalista.SIN_VERIFICAR, r.respuesta());
        List<MensajeChat> tercero = modelo.recibidos.get(2);
        assertEquals(ServicioAnalista.REESCRIBIR_ENFERMEDAD, tercero.get(tercero.size() - 1).contenido());
    }

    @Test
    void noDejaDecirQueSeEsperanCasos() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene riesgo alto de dengue y se esperan 120 casos."));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene riesgo alto de dengue y notificó 120 casos en la semana 45."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Riesgo de dengue en Guayas?"))).block();

        assertTrue(r.verificada(), r.respuesta());
        List<MensajeChat> tercero = modelo.recibidos.get(2);
        assertEquals(ServicioAnalista.REESCRIBIR_CASOS, tercero.get(tercero.size() - 1).contenido());
    }

    @Test
    void pideConsultarSiRespondeDeMemoria() {
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene 87 % de riesgo de dengue."));
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tiene 72,4 % de riesgo de dengue."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Y el dengue en Guayas?"))).block();

        assertEquals(ServicioAnalista.CONSULTAR, modelo.recibidos.get(1).get(modelo.recibidos.get(1).size() - 1).contenido());
        assertTrue(r.verificada(), r.respuesta());
        assertEquals(List.of("riesgo_provincias"), r.herramientas());
    }

    @Test
    void aceptaNingunaProvinciaCuandoElNivelEstaVacio() {
        assertFalse(ServicioAnalista.generaliza("ninguna provincia tiene riesgo alto", "En riesgo alto (0): ninguna."));
        assertTrue(ServicioAnalista.generaliza("ninguna provincia tiene riesgo alto", "En riesgo alto (1): Guayas."));
        assertTrue(ServicioAnalista.generaliza("todas las provincias del norte", "En riesgo alto (0): ninguna."));
    }

    @Test
    void laFichaTraeLosTresHorizontesYLosCasosNotificados() {
        String ficha = analista.ejecutar(new LlamadaHerramienta("ficha_provincia",
                Map.of("enfermedad", "dengue", "provincia", "guayas"))).block();
        assertTrue(ficha.startsWith("Dengue en Guayas (región Costa), con datos hasta la semana 45 de 2026"), ficha);
        assertTrue(ficha.contains("- Casos de dengue notificados en la semana 45 de 2026: 120 (umbral de brote para esa semana: 95)."), ficha);
        for (int h : List.of(2, 3, 4)) {
            assertTrue(ficha.contains("- Pronóstico de dengue a " + h + " semanas"), ficha);
        }
        assertTrue(ficha.contains("probabilidad de brote 72,4 %, riesgo alto, puesto 1"), ficha);

        // sin enfermedad pedida se consultan las dos; Manabí solo está en los datos de leptospirosis de la prueba
        String lasDos = analista.ejecutar(new LlamadaHerramienta("ficha_provincia", Map.of("provincia", "Manabí"))).block();
        assertTrue(lasDos.contains("Dengue: No conozco la provincia Manabí"), lasDos);
        assertTrue(lasDos.contains("Leptospirosis en Manabí (región Costa), con datos hasta la semana 44 de 2026"), lasDos);
    }

    @Test
    void resuelveLaProvinciaPorNombreSinTildes() {
        String error = analista.ejecutar(new LlamadaHerramienta("explicar_riesgo",
                Map.of("enfermedad", "dengue", "provincia", "Manabí"))).onErrorResume(e -> Mono.just(e.getMessage())).block();
        assertTrue(error.startsWith("No conozco la provincia Manabí: no es una provincia del Ecuador"), error);
        assertThrows(IllegalArgumentException.class,
                () -> analista.responder(List.of(MensajeChat.asistente("hola"))).block());
    }
}
