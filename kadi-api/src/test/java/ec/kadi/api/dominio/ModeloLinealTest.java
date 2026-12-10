package ec.kadi.api.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModeloLinealTest {

    // z = −1 + 0,5·casos + 0,1·lluvia_mm + 0,2 (costa)
    private final ModeloLineal modelo = new ModeloLineal("dengue", 3, 0.6, -1.0,
            List.of(new ModeloLineal.Variable("casos", 0.5, 2.0, 1.0),
                    new ModeloLineal.Variable("lluvia_mm", 0.1, 10.0, 20.0)),
            Map.of("costa", 0.2));

    @Test
    void calculaLaProbabilidadComoLaRegresionLogistica() {
        ModeloLineal.Evaluacion e = modelo.evaluar(Map.of("casos", 4.0, "lluvia_mm", 30.0), "costa");
        double z = -1 + 0.5 * 4 + 0.1 * 30 + 0.2;
        assertEquals(1 / (1 + Math.exp(-z)), e.probabilidad(), 1e-12);
        assertEquals("alto", e.nivel());
    }

    @Test
    void ordenaLosAportesPorCuantoMuevenElRiesgo() {
        ModeloLineal.Evaluacion e = modelo.evaluar(Map.of("casos", 4.0, "lluvia_mm", 30.0), "sierra");
        // casos: 0,5·(4 − 1) = 1,5; lluvia: 0,1·(30 − 20) = 1,0
        assertEquals("casos", e.aportes().get(0).variable());
        assertEquals(1.5, e.aportes().get(0).aporte(), 1e-12);
        assertEquals(1.0, e.aportes().get(1).aporte(), 1e-12);
    }

    @Test
    void usaLaMedianaCuandoFaltaUnValor() {
        ModeloLineal.Evaluacion sinCasos = modelo.evaluar(Map.of("lluvia_mm", 30.0), "sierra");
        ModeloLineal.Evaluacion conMediana = modelo.evaluar(Map.of("casos", 2.0, "lluvia_mm", 30.0), "sierra");
        assertEquals(conMediana.probabilidad(), sinCasos.probabilidad(), 1e-12);
    }

    @Test
    void elEscenarioDuplicaLaLluviaYConservaElPromedioDeLaAnomalia() {
        Map<String, Double> observados = Map.of("lluvia_mm", 40.0, "lluvia_lag1", 10.0, "lluvia_anomalia", 15.0,
                "agua_estancada_pct", 1.0, "agua_max_4s", 3.0, "temp_media_c", 26.0);
        Map<String, Double> v = new ModeloLineal.Escenario(2.0, 5.0, 1.0, 0).aplicar(observados);

        assertEquals(80.0, v.get("lluvia_mm"));
        assertEquals(20.0, v.get("lluvia_lag1"));
        assertEquals(55.0, v.get("lluvia_anomalia")); // promedio histórico 25 mm: 80 − 25
        assertEquals(5.0, v.get("agua_estancada_pct"));
        assertEquals(5.0, v.get("agua_max_4s"));
        assertEquals(27.0, v.get("temp_media_c"));
        assertThrows(IllegalArgumentException.class, () -> new ModeloLineal.Escenario(-1, null, 0, 0));
    }
}
