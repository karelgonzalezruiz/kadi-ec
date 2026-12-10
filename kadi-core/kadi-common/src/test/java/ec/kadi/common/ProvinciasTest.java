package ec.kadi.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ProvinciasTest {

    @Test
    void hayVeinticuatroProvinciasConCodigoInec() {
        assertEquals(24, Provincias.todas().size());
        for (int i = 1; i <= 24; i++) {
            String cod = String.format("%02d", i);
            assertTrue(Provincias.porCodigo(cod).isPresent(), "falta " + cod);
        }
    }

    @Test
    void lasRegionesSumanVeinticuatro() {
        Map<Region, Long> conteo = Provincias.todas().stream()
                .collect(Collectors.groupingBy(Provincia::region, Collectors.counting()));
        assertEquals(7, conteo.get(Region.COSTA));
        assertEquals(10, conteo.get(Region.SIERRA));
        assertEquals(6, conteo.get(Region.AMAZONIA));
        assertEquals(1, conteo.get(Region.INSULAR));
    }

    @Test
    void laVecindadEsSimetrica() {
        for (Provincia p : Provincias.todas()) {
            for (String v : Provincias.vecinosDe(p.codigo())) {
                assertTrue(Provincias.vecinosDe(v).contains(p.codigo()),
                        p.codigo() + " tiene a " + v + " pero no al revés");
            }
        }
    }

    @Test
    void ningunaProvinciaEsVecinaDeSiMisma() {
        for (Provincia p : Provincias.todas()) {
            assertFalse(Provincias.vecinosDe(p.codigo()).contains(p.codigo()));
        }
    }

    @Test
    void galapagosNoTieneVecinosYLasDemasSi() {
        assertTrue(Provincias.vecinosDe("20").isEmpty());
        for (Provincia p : Provincias.todas()) {
            if (!p.codigo().equals("20")) {
                assertFalse(Provincias.vecinosDe(p.codigo()).isEmpty(), p.nombre());
            }
        }
    }

    @Test
    void guayasLimitaConLasProvinciasCosteras() {
        Set<String> guayas = Provincias.vecinosDe("09");
        assertTrue(guayas.containsAll(Set.of("13", "12", "24", "07")));
    }
}
