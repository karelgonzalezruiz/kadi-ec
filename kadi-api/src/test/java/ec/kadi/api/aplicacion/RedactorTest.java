package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import ec.kadi.api.dominio.puertos.salida.RedaccionesGuardadas;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RedactorTest {

    private final AtomicInteger llamadas = new AtomicInteger();

    /** Responde lo que se le pide repetir de los hechos, tras una pequeña espera. */
    private final ModeloLenguaje modelo = new ModeloLenguaje() {
        @Override
        public String nombre() {
            return "prueba";
        }

        @Override
        public Mono<String> completar(String sistema, String usuario) {
            llamadas.incrementAndGet();
            return Mono.just(usuario.lines().skip(1).findFirst().orElse("")).delayElement(Duration.ofMillis(50));
        }
    };

    /** Una base en memoria. */
    private static final class Base implements RedaccionesGuardadas {
        final Map<String, Guardada> filas = new ConcurrentHashMap<>();

        @Override
        public Mono<Guardada> buscar(String clave) {
            return Mono.justOrEmpty(filas.get(clave));
        }

        @Override
        public Mono<Void> guardar(String clave, Guardada texto) {
            filas.put(clave, texto);
            return Mono.empty();
        }
    }

    @Test
    void loRedactadoSobreviveAUnReinicio() {
        Base base = new Base();
        Redactor.Texto primero = new Redactor(modelo, base).redactar("s", "Guayas: 72,4 %.", "plantilla").block();
        // otra instancia, como después de reiniciar la API: lee la base y no llama al modelo
        Redactor.Texto despues = new Redactor(modelo, base).redactar("s", "Guayas: 72,4 %.", "plantilla").block();

        assertEquals(Redaccion.OLLAMA, primero.fuente());
        assertEquals(primero, despues);
        assertEquals(1, llamadas.get());
        assertEquals(1, base.filas.size());
    }

    @Test
    void conDatosNuevosSeRedactaOtraVez() {
        Redactor r = new Redactor(modelo, new Base());
        r.redactar("s", "Guayas: 72,4 %.", "plantilla").block();
        Redactor.Texto nuevo = r.redactar("s", "Guayas: 80,1 %.", "plantilla").block();

        assertEquals("Guayas: 80,1 %.", nuevo.texto());
        assertEquals(2, llamadas.get());
    }

    @Test
    void dosPedidosALaVezCompartenLaRedaccion() {
        Redactor r = new Redactor(modelo, new Base());
        List<Redactor.Texto> textos = Mono.zip(r.redactar("s", "Manabí: 22,6 %.", "p"), r.redactar("s", "Manabí: 22,6 %.", "p"))
                .map(t -> List.of(t.getT1(), t.getT2())).block();

        assertEquals(textos.get(0), textos.get(1));
        assertEquals(1, llamadas.get());
    }

    @Test
    void laPlantillaNoSeGuarda() {
        Base base = new Base();
        Redactor.Texto t = new Redactor(modelo, base).redactar("s", "Loja: 31,5 %.", "La plantilla", texto -> false).block();

        assertEquals(Redaccion.PLANTILLA, t.fuente());
        assertTrue(base.filas.isEmpty());
    }
}
