package ec.kadi.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class AnticipacionTest {

    private static TreeMap<Integer, Integer> serie(int desde, int... brotes) {
        TreeMap<Integer, Integer> s = new TreeMap<>();
        for (int i = 0; i < brotes.length; i++) {
            s.put(desde + i, brotes[i]);
        }
        return s;
    }

    @Test
    void midLaDistanciaDesdeLaPrimeraAlertaHastaElInicio() {
        // brote empieza en la semana 105; alertas en 101 y 103
        Map<String, TreeMap<Integer, Integer>> brotes = Map.of("12", serie(100, 0, 0, 0, 0, 0, 1, 1, 0));
        Map<String, Set<Integer>> alertas = Map.of("12", Set.of(101, 103));
        Anticipacion.Resultado r = Anticipacion.calcular(brotes, alertas, 100, 107, 6);
        assertEquals(1, r.episodios());
        assertEquals(1, r.detectados());
        assertEquals(4.0, r.semanasPromedio(), 1e-9);
    }

    @Test
    void unBroteSinAlertaPreviaNoCuentaComoDetectado() {
        Map<String, TreeMap<Integer, Integer>> brotes = Map.of("09", serie(10, 0, 1, 0, 0, 1));
        Map<String, Set<Integer>> alertas = Map.of("09", Set.of(12));
        Anticipacion.Resultado r = Anticipacion.calcular(brotes, alertas, 10, 14, 6);
        assertEquals(2, r.episodios());
        // el brote de la semana 11 no tuvo alerta antes; el de la 14 sí (alerta en la 12)
        assertEquals(1, r.detectados());
        assertEquals(2.0, r.semanasPromedio(), 1e-9);
    }

    @Test
    void ignoraAlertasFueraDeLaVentana() {
        Map<String, TreeMap<Integer, Integer>> brotes = Map.of("07", serie(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1));
        Map<String, Set<Integer>> alertas = Map.of("07", Set.of(2));
        Anticipacion.Resultado r = Anticipacion.calcular(brotes, alertas, 1, 10, 6);
        assertEquals(1, r.episodios());
        assertEquals(0, r.detectados());
    }
}
