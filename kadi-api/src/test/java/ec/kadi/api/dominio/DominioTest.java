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
    void calculaLasFechasDeLaSemanaEpidemiologicaComoElMsp() {
        // valores de la tabla semana_provincia (calendario de la ingesta)
        assertEquals(java.time.LocalDate.of(2019, 12, 29), Semana.inicioDe(2020, 1));
        assertEquals(java.time.LocalDate.of(2020, 12, 27), Semana.inicioDe(2020, 53));
        assertEquals(java.time.LocalDate.of(2023, 12, 31), Semana.inicioDe(2024, 1));
        assertEquals(java.time.LocalDate.of(2025, 12, 28), Semana.inicioDe(2025, 53));
        assertEquals(java.time.LocalDate.of(2026, 11, 22), Semana.inicioDe(2026, 47));
        assertEquals("del 22 al 28 de noviembre de 2026", TextoExplicacion.rango(Semana.inicioDe(2026, 47)));
        assertEquals("del 27 de diciembre de 2026 al 2 de enero de 2027",
                TextoExplicacion.rango(java.time.LocalDate.of(2026, 12, 27)));
        assertEquals("del 29 de noviembre al 5 de diciembre de 2026",
                TextoExplicacion.rango(java.time.LocalDate.of(2026, 11, 29)));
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
