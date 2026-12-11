package ec.kadi.api.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CurvasTest {

    private static Curvas.Observacion obs(int anio, double p, boolean brote) {
        return new Curvas.Observacion(anio, p, brote);
    }

    @Test
    void calculaAucRocPrecisionPromedioYPuntoDeOperacion() {
        List<Curvas.Observacion> datos = List.of(
                obs(2025, 0.9, true), obs(2025, 0.8, false), obs(2025, 0.7, true), obs(2025, 0.1, false));

        Curvas.Conjunto c = Curvas.calcular("prueba", 2025, 2025, datos, 0.75, 200);

        assertEquals(2, c.positivos());
        assertEquals(2, c.negativos());
        assertEquals(0.5, c.prevalencia());
        assertEquals(0.75, c.aucRoc());
        assertEquals(0.8333, c.aucPr());
        assertEquals(new Curvas.Punto(0.75, 0.5, 0.5, 0.5), c.operacion());
        assertEquals(5, c.puntos().size());
        assertEquals(new Curvas.Punto(0.1, 1.0, 1.0, 0.5), c.puntos().get(4));
    }

    @Test
    void lasProbabilidadesEmpatadasSonUnSoloUmbral() {
        List<Curvas.Observacion> datos = List.of(
                obs(2025, 0.5, true), obs(2025, 0.5, false), obs(2025, 0.2, false));

        Curvas.Conjunto c = Curvas.calcular("prueba", 2025, 2025, datos, null, 200);

        assertEquals(3, c.puntos().size());
        assertEquals(new Curvas.Punto(0.5, 0.5, 1.0, 0.5), c.puntos().get(1));
        assertEquals(0.75, c.aucRoc());
        assertNull(c.operacion());
    }

    @Test
    void separaValidacionYPruebaPorAnioYReduceLosPuntos() {
        List<Curvas.Observacion> datos = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            datos.add(obs(2022 + i % 5, i / 1000.0, i % 7 == 0));
        }
        datos.add(obs(2021, 0.99, true));

        Curvas curvas = Curvas.de("dengue", 3, "regresion_logistica", 0.6, datos);

        assertEquals(List.of("validacion", "prueba"), curvas.conjuntos().stream().map(Curvas.Conjunto::conjunto).toList());
        Curvas.Conjunto validacion = curvas.conjuntos().get(0);
        Curvas.Conjunto prueba = curvas.conjuntos().get(1);
        assertEquals(600, validacion.positivos() + validacion.negativos());
        assertEquals(400, prueba.positivos() + prueba.negativos());
        assertEquals(2026, prueba.hasta());
        assertEquals(Curvas.MAX_PUNTOS, validacion.puntos().size());
        assertEquals(new Curvas.Punto(1.0, 0.0, 0.0, 1.0), validacion.puntos().get(0));
        assertEquals(1.0, validacion.puntos().get(Curvas.MAX_PUNTOS - 1).recall());
    }

    @Test
    void resumeLaSerieNacionalPorAnio() {
        List<PuntoSerie> serie = List.of(
                punto(2024, 1, 100.0, 0, 10.0),
                punto(2024, 2, 250.0, 3, 20.0),
                punto(2025, 1, 40.0, 1, null));

        List<ResumenAnual> resumen = ResumenAnual.desde("dengue", serie);

        assertEquals(List.of(
                new ResumenAnual("dengue", 2024, 2, 350.0, 1, 3, 15.0),
                new ResumenAnual("dengue", 2025, 1, 40.0, 1, 1, null)), resumen);
    }

    private static PuntoSerie punto(int anio, int semana, Double casos, int enBrote, Double lluvia) {
        return new PuntoSerie(anio, semana, LocalDate.of(anio, 1, 1), casos, null, null, enBrote,
                lluvia, null, null, null, null, null, null, false);
    }
}
