package ec.kadi.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CalibracionTest {

    @Test
    void acercaLaProbabilidadALaFrecuenciaReal() {
        // dice 80 % y pasa 3 de cada 10 veces; dice 20 % y pasa 1 de cada 20
        List<Metricas.Punto> puntos = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            puntos.add(new Metricas.Punto(0.8, i < 30 ? 1 : 0));
            puntos.add(new Metricas.Punto(0.2, i < 5 ? 1 : 0));
        }
        Calibracion c = Calibracion.ajustar(puntos);
        assertEquals(0.30, c.aplicar(0.8), 0.005);
        assertEquals(0.05, c.aplicar(0.2), 0.005);
        assertTrue(c.aplicar(0.9) > c.aplicar(0.8));
    }

    @Test
    void sinBrotesNoCambiaNada() {
        Calibracion c = Calibracion.ajustar(List.of(new Metricas.Punto(0.7, 0), new Metricas.Punto(0.2, 0)));
        assertEquals(0.7, c.aplicar(0.7), 1e-9);
    }

    @Test
    void siElModeloAciertaAlRevesNoSeInvierte() {
        Calibracion c = Calibracion.ajustar(List.of(new Metricas.Punto(0.9, 0), new Metricas.Punto(0.6, 0),
                new Metricas.Punto(0.4, 1), new Metricas.Punto(0.5, 0), new Metricas.Punto(0.3, 1), new Metricas.Punto(0.7, 1)));
        assertTrue(c.aplicar(0.9) > c.aplicar(0.1));
    }
}
