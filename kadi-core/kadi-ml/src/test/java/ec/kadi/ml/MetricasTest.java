package ec.kadi.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MetricasTest {

    private static final List<Metricas.Punto> PUNTOS = List.of(
            new Metricas.Punto(0.9, 1),
            new Metricas.Punto(0.8, 1),
            new Metricas.Punto(0.6, 0),
            new Metricas.Punto(0.4, 1),
            new Metricas.Punto(0.3, 0),
            new Metricas.Punto(0.1, 0));

    @Test
    void cuentaLaMatrizDeConfusion() {
        Metricas.Resumen r = Metricas.evaluar(PUNTOS, 0.5);
        assertEquals(2, r.vp());
        assertEquals(1, r.fp());
        assertEquals(1, r.fn());
        assertEquals(2, r.vn());
        assertEquals(2.0 / 3, r.recall(), 1e-9);
        assertEquals(2.0 / 3, r.precision(), 1e-9);
        assertEquals(2.0 / 3, r.f1(), 1e-9);
    }

    @Test
    void elUmbralF2PrefiereNoPerderBrotes() {
        // con 0.35 se detectan los tres brotes a costa de un falso positivo más
        double umbral = Metricas.mejorUmbralF2(PUNTOS);
        Metricas.Resumen r = Metricas.evaluar(PUNTOS, umbral);
        assertEquals(1.0, r.recall(), 1e-9);
        assertTrue(umbral > 0.3 && umbral <= 0.4, "umbral " + umbral);
    }

    @Test
    void sinPositivosNoDivideEntreCero() {
        Metricas.Resumen r = Metricas.evaluar(List.of(new Metricas.Punto(0.2, 0)), 0.5);
        assertEquals(0.0, r.recall());
        assertEquals(0.0, r.f1());
    }
}
