package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.puertos.salida.GeneradorPdf;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ServicioBoletinTest {

    private final AtomicInteger llamadas = new AtomicInteger();
    private final List<String> fuentes = new ArrayList<>();
    private final GeneradorPdf pdf = boletin -> {
        boletin.secciones().forEach(s -> fuentes.add(s.fuenteResumen()));
        return new byte[0];
    };

    private ServicioBoletin conModelo(Mono<String> respuesta) {
        ModeloLenguaje modelo = new ModeloLenguaje() {
            @Override
            public String nombre() {
                return "falso";
            }

            @Override
            public Mono<String> completar(String sistema, String usuario) {
                llamadas.incrementAndGet();
                return respuesta;
            }
        };
        return new ServicioBoletin(ServicioAnalistaTest.CONSULTAS, new Redactor(modelo), pdf, Clock.systemUTC(), 3);
    }

    @Test
    void elSegundoBoletinNoVuelveARedactar() {
        ServicioBoletin s = conModelo(Mono.just("Se recomienda reforzar la vigilancia."));

        s.generar(null, null).block();
        s.generar(null, null).block();

        assertEquals(2, llamadas.get(), "una redacción por enfermedad, no por boletín");
        assertEquals(List.of(Redaccion.OLLAMA, Redaccion.OLLAMA, Redaccion.OLLAMA, Redaccion.OLLAMA), fuentes);
    }

    @Test
    void sinModeloSaleConLaPlantilla() {
        conModelo(Mono.error(new IllegalStateException("apagado"))).generar(null, null).block();

        assertEquals(List.of(Redaccion.PLANTILLA, Redaccion.PLANTILLA), fuentes);
    }
}
