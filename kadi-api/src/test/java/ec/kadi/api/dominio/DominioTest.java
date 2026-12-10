package ec.kadi.api.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DominioTest {

    @Test
    void leeLasImportanciasQueGuardaKadiMl() {
        List<ModeloElegido.Importancia> lista =
                ModeloElegido.leerImportancias("casos_lag1=0.213;lluvia_lag3=0.101;roto;agua=x");

        assertEquals(List.of(new ModeloElegido.Importancia("casos_lag1", 0.213),
                new ModeloElegido.Importancia("lluvia_lag3", 0.101)), lista);
        assertTrue(ModeloElegido.leerImportancias("").isEmpty());
        assertTrue(ModeloElegido.leerImportancias(null).isEmpty());
    }

    @Test
    void convierteAnioSemanaEnClaveOrdenable() {
        assertEquals(202340, Semana.clave("2023-40"));
        assertEquals(202401, Semana.clave(" 2024-1 "));
        assertTrue(Semana.clave("2023-52") < Semana.clave("2024-1"));
        assertThrows(IllegalArgumentException.class, () -> Semana.clave("2024"));
        assertThrows(IllegalArgumentException.class, () -> Semana.clave("2024-60"));
    }
}
