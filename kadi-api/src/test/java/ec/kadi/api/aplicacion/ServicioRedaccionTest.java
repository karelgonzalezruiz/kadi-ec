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
        String texto = "Guayas está en riesgo alto de dengue a 3 semanas, con 72,4 % de probabilidad. "
                + "La lluvia acumulada llegó a 180 mm, el doble de lo habitual.";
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

    @Test
    void usaLaPlantillaSiOllamaNoResponde() {
        Redaccion r = new ServicioRedaccion(null,
                responde(Mono.error(new IllegalStateException("conexión rechazada")), new AtomicInteger()))
                .redactar(explicacion).block();

        assertEquals(Redaccion.PLANTILLA, r.fuente());
        assertTrue(r.texto().contains("eliminación de criaderos"));
    }
}
