package ec.kadi.api.aplicacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.Semana;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Lo que el chat recibe del clima, de la época del año y de la comparación de modelos. */
class ServicioAnalistaDatosTest {

    private static PuntoSerie punto(int anio, int semana, double casos, double lluvia, double agua, double temp, double humedad) {
        return new PuntoSerie(anio, semana, Semana.inicioDe(anio, semana), casos, 10.0, 0, null, lluvia, null, temp, humedad,
                agua, null, null, false);
    }

    @Test
    void elClimaDeLaSemanaSeComparaConLoNormal() {
        List<PuntoSerie> serie = List.of(punto(2026, 46, 1, 2, 5, 26, 80), punto(2026, 47, 1, 5, 5, 26, 80),
                punto(2026, 48, 1, 14.1, 5, 26.5, 60));
        String texto = ServicioAnalista.climaFrenteALoNormal(serie);

        assertTrue(texto.contains("Lluvia en la semana 48 de 2026: 14,1 mm; lo normal (mediana desde 2020): 5 mm, más de lo normal"), texto);
        assertTrue(texto.contains("Agua estancada (satélite) en la semana 48 de 2026: 5 % del área"), texto);
        assertTrue(texto.contains("Temperatura media en la semana 48 de 2026: 26,5 °C; lo normal (mediana desde 2020): 26 °C, parecido a lo normal"), texto);
        assertTrue(texto.contains("Humedad media en la semana 48 de 2026: 60 %; lo normal (mediana desde 2020): 80 %, menos de lo normal"), texto);
    }

    @Test
    void laEpocaDelAnioUsaSoloAniosCompletos() {
        List<PuntoSerie> serie = new ArrayList<>();
        for (int s = 1; s <= 52; s++) {
            // marzo y abril con muchos casos; el año en curso no cuenta
            double casos = s >= 10 && s <= 17 ? 100 : 10;
            serie.add(punto(2025, s, casos, 0, 0, 0, 0));
            serie.add(punto(2026, s, 999, 0, 0, 0, 0));
        }
        String texto = ServicioAnalista.epocaDelAnio("dengue", "el país", serie);

        assertTrue(texto.contains("promedio de cada mes en 2025 a 2025"), texto);
        assertTrue(texto.contains("Meses con más casos: marzo (100), abril"), texto);
        assertTrue(!texto.contains("999"), texto);
    }

    private static Metrica metrica(String modelo, String conjunto, boolean ganador, double aucPr) {
        return new Metrica("leptospirosis", 3, modelo, conjunto, ganador, 0.15, 0.5, 0.3, null, null, null, aucPr,
                null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void laComparacionNombraATodosLosModelosYLaRegla() {
        String texto = ServicioAnalista.comparacion("leptospirosis", List.of(
                metrica("random_forest", "validacion", false, 0.31), metrica("regresion_logistica", "validacion", true, 0.42),
                metrica("persistencia", "validacion", false, 0.25), metrica("regresion_logistica", "prueba", true, 0.39)));

        assertTrue(texto.indexOf("regresión logística: 0,42 (el elegido)") < texto.indexOf("random forest: 0,31"), texto);
        assertTrue(texto.contains("persistencia (línea base): 0,25"), texto);
        assertTrue(texto.contains("gana el modelo con mayor AUC PR en la validación 2022 a 2024"), texto);
    }

    @Test
    void lasCiudadesYAbreviaturasLlevanASuProvincia() {
        assertEquals("pichincha", ServicioAnalista.nombreDeProvincia("Quito"));
        assertEquals("guayas", ServicioAnalista.nombreDeProvincia("Guayaquil"));
        assertEquals("santo domingo", ServicioAnalista.nombreDeProvincia("sto domingo"));
        assertEquals("santa elena", ServicioAnalista.nombreDeProvincia("Sta. Elena"));
        assertEquals("manabi", ServicioAnalista.nombreDeProvincia("provincia de Manabí"));
        assertEquals("Amazonía", ServicioAnalista.region("22"));
        assertEquals("Sierra", ServicioAnalista.region("18"));
    }

    @Test
    void laGuiaNombraLaProvinciaYLosConceptos() {
        assertEquals("riesgo en pichincha", ServicioAnalista.nombreDeProvinciaEnTexto("¿Riesgo en Quito?"));
        assertEquals("riesgo lepto santo domingo", ServicioAnalista.nombreDeProvinciaEnTexto("riesgo lepto sto domingo"));
        assertTrue(ServicioAnalista.guia("¿Qué significa riesgo medio?", List.of()).contains("como_funciona_kadi"));
        assertTrue(ServicioAnalista.guia("¿Qué es el umbral endémico?", List.of()).contains("como_funciona_kadi"));
        assertEquals("", ServicioAnalista.guia("¿Cuántos casos hubo en 2023?", List.of()));
        assertTrue(ServicioAnalista.guia("x", List.of("Santa Elena")).contains("la provincia Santa Elena"));
    }
}
