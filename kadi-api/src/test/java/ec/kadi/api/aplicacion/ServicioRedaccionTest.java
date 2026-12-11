package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ServicioRedaccionTest {

    private final Explicacion explicacion = new Explicacion("dengue", 3, "09", "Guayas", 2026, 45, 0.724, "alto", 0.45,
            List.of(new ModeloLineal.Aporte("lluvia_acum_4s", "lluvia de las 4 semanas anteriores", 180.0, 90.0, 0.8),
                    new ModeloLineal.Aporte("casos", "casos de la semana", 120.0, 40.0, 0.5),
                    new ModeloLineal.Aporte("temp_media_c", "temperatura media", 22.0, 25.5, -0.2)));

    private static ModeloLenguaje responde(Mono<String> respuesta, AtomicInteger llamadas) {
        return new ModeloLenguaje() {
            @Override
            public String nombre() {
                return "qwen3.5:4b";
            }

            @Override
            public Mono<String> completar(String sistema, String usuario) {
                llamadas.incrementAndGet();
                return respuesta;
            }
        };
    }

    @Test
    void usaElTextoDelModeloSiSoloTraeCifrasDeLosHechos() {
        AtomicInteger llamadas = new AtomicInteger();
        String texto = "Guayas tiene riesgo alto de dengue para la semana del 29 de noviembre al 5 de diciembre de 2026, "
                + "con 72,4 % de probabilidad. El riesgo es alto porque el clima de las últimas semanas suma algo de riesgo y "
                + "hubo 120 casos en la última semana reportada. Se recomienda reforzar la vigilancia de casos febriles.";
        ServicioRedaccion s = new ServicioRedaccion(null, responde(Mono.just(texto), llamadas));

        Redaccion r = s.redactar(explicacion).block();
        Redaccion otra = s.redactar(explicacion).block();

        assertEquals(Redaccion.OLLAMA, r.fuente());
        assertEquals(texto, r.texto());
        assertEquals(r, otra);
        assertEquals(1, llamadas.get(), "la segunda vez sale de memoria");
    }

    @Test
    void usaLaPlantillaSiElModeloInventaUnaCifra() {
        String inventado = "Guayas tiene riesgo alto: se esperan 500 casos.";
        Redaccion r = new ServicioRedaccion(null, responde(Mono.just(inventado), new AtomicInteger()))
                .redactar(explicacion).block();

        assertEquals(Redaccion.PLANTILLA, r.fuente());
        assertTrue(r.texto().startsWith("Guayas tiene riesgo alto de un brote de dengue para la semana del "), r.texto());
        assertTrue(r.texto().contains("la probabilidad es de 72,4 %"), r.texto());
        assertTrue(TextoExplicacion.soloCifrasDe(r.texto(), TextoExplicacion.hechos(explicacion)));
    }

    private static Explicacion conBrote(String enfermedad, String cod, String nivel, double brote, double casos, double razon,
                                        double semanas) {
        double signo = brote > 0 ? 1 : -1;
        return new Explicacion(enfermedad, 3, cod, "Galápagos", 2026, 48, 0.5367, nivel, 0.5, List.of(
                new ModeloLineal.Aporte("razon_umbral", "", razon, 0.4, 0.9 * signo),
                new ModeloLineal.Aporte("casos", "", casos, 26.0, 0.1 * signo),
                new ModeloLineal.Aporte("brote", "", brote, 0.1, 0.3 * signo),
                new ModeloLineal.Aporte("semanas_desde_brote", "", semanas, 32.0, 0.4 * signo),
                new ModeloLineal.Aporte("vecinos_tasa_lag1", "", 0.0, 5.9, -0.2),
                new ModeloLineal.Aporte("densidad_hab_km2", "", 337.0, 86.0, -0.3)));
    }

    @Test
    void lasRazonesSonCiertasYNoSeRepiten() {
        String alto = TextoExplicacion.plantilla(conBrote("dengue", "20", "alto", 1, 12, 2.5375, 1));
        assertTrue(alto.contains("hubo 12 casos en la última semana reportada, cuando el máximo normal para la época es 3"), alto);
        assertTrue(alto.contains("ya hay un brote en curso"), alto);
        // Galápagos no tiene vecinas y la densidad no explica nada de la semana
        assertTrue(!alto.contains("vecinas") && !alto.contains("densidad"), alto);

        String bajo = TextoExplicacion.plantilla(conBrote("leptospirosis", "02", "bajo", 0, 0, 0, 52));
        assertTrue(bajo.contains("El riesgo es bajo porque no hubo casos en la última semana reportada"), bajo);
        assertTrue(bajo.contains("hace un año o más que no hay un brote"), bajo);
        assertTrue(!bajo.contains("52"), bajo);
    }

    @Test
    void rechazaLoQueElModeloDeLenguajeInventa() {
        Explicacion e = conBrote("leptospirosis", "02", "bajo", 0, 0, 0, 52);
        String base = "Para la semana del 20 al 26 de diciembre de 2026 el riesgo es bajo, con 53,7 %. ";
        base += "El riesgo es bajo porque no hubo casos en la última semana reportada y hace un año o más que no hay un brote. ";
        assertTrue(TextoExplicacion.fiel(base + "Se recomienda reforzar el control de roedores.", e), TextoExplicacion.hechos(e));
        assertTrue(!TextoExplicacion.fiel(base + "Aun así, hay un brote en curso.", e));
        assertTrue(!TextoExplicacion.fiel(base + "Eso reduce la circulación del virus.", e));
        assertTrue(!TextoExplicacion.fiel(base + "Pasó mucho tiempo desde el último caso.", e));
        assertTrue(!TextoExplicacion.fiel(base + "La humedad ayuda.", e));
        assertTrue(!TextoExplicacion.fiel("El riesgo es bajo.", e), "sin la semana ni el porcentaje");
    }

    @Test
    void usaLaPlantillaSiOllamaNoResponde() {
        Redaccion r = new ServicioRedaccion(null,
                responde(Mono.error(new IllegalStateException("conexión rechazada")), new AtomicInteger()))
                .redactar(explicacion).block();

        assertEquals(Redaccion.PLANTILLA, r.fuente());
        assertTrue(r.texto().contains("eliminación de criaderos"));
    }

    @Test
    void conRiesgoBajoRecomiendaMantenerYNoReforzar() {
        assertTrue(TextoExplicacion.prevencion("leptospirosis", "bajo").startsWith("mantener el control de roedores"));
        assertTrue(TextoExplicacion.prevencion("dengue", "medio").startsWith("reforzar"));
        assertTrue(TextoExplicacion.prevencion("dengue", "alto").startsWith("reforzar"));
    }
}
