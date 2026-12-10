package ec.kadi.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ValidacionTest {

    private static Map<String, Object> base() {
        Map<String, Object> m = new HashMap<>();
        m.put("cod_prov", "09");
        m.put("anio", 2026);
        m.put("semana_epi", 14);
        return m;
    }

    @Test
    void aceptaMensajesValidosConValoresAusentes() {
        Map<String, Object> casos = base();
        casos.put("enfermedad", "dengue");
        casos.put("casos", 12.0);
        assertNull(Validacion.motivo("casos-reportados", casos));

        Map<String, Object> clima = base();
        clima.put("temp_media_c", 26.5);
        clima.put("humedad_media_pct", null);
        assertNull(Validacion.motivo("clima", clima));
    }

    @Test
    void rechazaConElMotivo() {
        assertEquals("JSON ilegible", Validacion.motivo("clima", null));

        Map<String, Object> m = base();
        m.put("cod_prov", "99");
        assertEquals("provincia desconocida: 99", Validacion.motivo("clima", m));

        m = base();
        m.put("semana_epi", 54);
        assertEquals("semana epidemiológica inválida: 54", Validacion.motivo("clima", m));

        m = base();
        m.put("enfermedad", "dengue");
        m.put("casos", -3.0);
        assertEquals("casos fuera de rango: -3.0", Validacion.motivo("casos-reportados", m));

        m = base();
        m.put("humedad_media_pct", 140.0);
        assertEquals("humedad fuera de rango: 140.0", Validacion.motivo("clima", m));

        m = base();
        m.put("agua_pct", 120.0);
        assertEquals("agua estancada fuera de rango: 120.0", Validacion.motivo("satelite-agua", m));
    }
}
