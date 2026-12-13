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
            return Mono.just(respuestas.removeFirst());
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
        assertTrue(resultado.contenido().contains("1. Guayas: riesgo alto, 72,4 %, 120 casos esa semana"));
    }

    @Test
    void pideReescribirSiInventaUnaCifraYMarcaSiInsiste() {
        modelo.respuestas.add(pide("riesgo_provincias", Map.of("enfermedad", "dengue")));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tendrá 900 casos."));
        modelo.respuestas.add(MensajeChat.asistente("Guayas tendrá unos 900 casos."));

        RespuestaAnalista r = analista.responder(List.of(MensajeChat.usuario("¿Cuántos casos habrá en Guayas?"))).block();

        assertFalse(r.verificada());
        List<MensajeChat> tercero = modelo.recibidos.get(2);
        assertEquals(ServicioAnalista.REESCRIBIR, tercero.get(tercero.size() - 1).contenido());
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
        assertTrue(datos.contains("En riesgo alto (1): Guayas.\nEn riesgo medio (1): Santo Domingo de los Tsáchilas.\n"
                + "En riesgo bajo (0): ninguna."));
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

    @Test
    void resuelveLaProvinciaPorNombreSinTildes() {
        String error = analista.ejecutar(new LlamadaHerramienta("explicar_riesgo",
                Map.of("enfermedad", "dengue", "provincia", "Manabí"))).onErrorResume(e -> Mono.just(e.getMessage())).block();
        assertEquals("No conozco la provincia Manabí", error);
        assertThrows(IllegalArgumentException.class,
                () -> analista.responder(List.of(MensajeChat.asistente("hola"))).block());
    }
}
