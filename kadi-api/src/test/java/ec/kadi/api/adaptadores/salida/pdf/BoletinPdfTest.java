package ec.kadi.api.adaptadores.salida.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Boletin;
import ec.kadi.api.dominio.Comparacion;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.TextoBoletin;
import ec.kadi.api.dominio.TextoExplicacion;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class BoletinPdfTest {

    static final String GEOJSON = """
            {"type":"FeatureCollection","features":[
             {"type":"Feature","id":"09","geometry":{"type":"MultiPolygon","coordinates":[[[[-80.5,-3],[-79.5,-3],[-79.5,-1.5],[-80.5,-1.5],[-80.5,-3]]]]},
              "properties":{"lat":-2.2,"lon":-80.0}},
             {"type":"Feature","id":"17","geometry":{"type":"MultiPolygon","coordinates":[[[[-79,-0.8],[-77.5,-0.8],[-77.5,0.4],[-79,0.4],[-79,-0.8]]]]},
              "properties":{"lat":-0.2,"lon":-78.3}},
             {"type":"Feature","id":"20","geometry":{"type":"MultiPolygon","coordinates":[[[[-91.5,-1],[-90,-1],[-90,0.5],[-91.5,0.5],[-91.5,-1]]],[[[-89.6,-1],[-89.2,-1],[-89.2,-0.6],[-89.6,-0.6],[-89.6,-1]]]]},
              "properties":{"lat":-0.7,"lon":-90.5}}]}""";

    /** Serie nacional de 2025 (200 casos por semana) y de 2026 hasta la semana 45 (300 + 10 por semana). */
    static List<PuntoSerie> serie() {
        List<PuntoSerie> serie = new ArrayList<>();
        for (int s = 1; s <= 52; s++) {
            serie.add(punto(2025, s, 200.0, 0));
        }
        for (int s = 1; s <= 45; s++) {
            serie.add(punto(2026, s, 300.0 + s * 10, s == 45 ? 3 : 1));
        }
        return serie;
    }

    private static PuntoSerie punto(int anio, int semana, double casos, int enBrote) {
        return new PuntoSerie(anio, semana, null, casos, 500.0, null, enBrote, 40.0, 5.0, 26.0, 80.0, 1.0, null, null,
                anio == 2026 && semana == 40);
    }

    static Boletin.Seccion seccion(String enfermedad, String resumen) {
        List<RiesgoProvincia> provincias = List.of(
                new RiesgoProvincia("09", "Guayas", "costa", 2026, 45, 3, 0.724, "alto", 1, null, 12345.0, 2.6, 95.0, 80.0, 1.2),
                new RiesgoProvincia("17", "Pichincha", "sierra", 2026, 45, 3, 0.31, "medio", 2, null, 15.0, 0.4, 20.0, 30.0, 0.0),
                new RiesgoProvincia("20", "Galápagos", "insular", 2026, 45, 3, 0.05, "bajo", 3, null, null, null, null, null, null));
        List<PuntoSerie> serie = serie();
        Metrica m = new Metrica(enfermedad, 3, "regresion_logistica", "prueba", true, 0.59, 0.71, 0.49, 0.58, 0.65,
                0.84, 0.648, 30L, 22L, 13L, 400L, 0.24, 140, 88, 5.01, "regParam=0.05, elasticNet=0.0", 0.49);
        return new Boletin.Seccion(enfermedad, 2026, 45, 3, resumen, "ollama", "qwen3.5:4b-q8_0", provincias,
                serie.subList(serie.size() - 12, serie.size()), Comparacion.de(serie, 2026, 45), m);
    }

    static Boletin boletin(String resumen) {
        return new Boletin(2026, 45, 3, List.of(seccion("dengue", resumen), seccion("leptospirosis", resumen)), GEOJSON,
                Instant.parse("2026-12-10T05:00:00Z"));
    }

    @Test
    void generaLaCaratulaUnaPaginaPorEnfermedadYLaNacionalConTextoExtraible() throws Exception {
        byte[] pdf = new BoletinPdf().boletin(boletin("Guayas sigue en riesgo alto 🔴 con 72,4 % de probabilidad ≥ lo normal."));

        Path dir = Files.createDirectories(Path.of("build", "boletin-prueba"));
        Files.write(dir.resolve("boletin.pdf"), pdf);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertEquals(4, doc.getNumberOfPages());
            PDFTextStripper soloCaratula = new PDFTextStripper();
            soloCaratula.setEndPage(1);
            String caratula = soloCaratula.getText(doc);
            assertTrue(caratula.contains("Boletín") && caratula.contains("N.º 45-2026"), caratula);
            assertTrue(caratula.contains("Semana 45, del 8 al 14 de noviembre de 2026"), caratula);
            String texto = new PDFTextStripper().getText(doc);
            assertTrue(texto.contains("BOLETÍN EPIDEMIOLÓGICO SEMANAL"), texto);
            assertTrue(texto.contains("N.º 45-2026"), texto);
            assertTrue(texto.contains("Semana epidemiológica 45, del 8 al 14 de noviembre de 2026"), texto);
            assertTrue(texto.contains("Guayas sigue en riesgo alto con 72,4 % de probabilidad ≥ lo normal."), texto);
            assertTrue(texto.contains("DENGUE") && texto.contains("LEPTOSPIROSIS"), texto);
            assertTrue(texto.contains("Puntos clave"), texto);
            assertTrue(texto.contains("Confiabilidad del pronóstico"), texto);
            assertTrue(texto.contains("detectaron, 3 semanas antes"), texto);
            assertTrue(texto.contains("LAS 24 PROVINCIAS"), texto);
            assertTrue(texto.contains("AUC ROC 0,84"), texto);
            assertTrue(texto.contains("Página 4 de 4"), texto);
            PDFRenderer render = new PDFRenderer(doc);
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                BufferedImage img = render.renderImageWithDPI(i, 110);
                ImageIO.write(img, "png", new File(dir.toFile(), "pagina-" + (i + 1) + ".png"));
            }
        }
    }

    @Test
    void lasNotasAclaranElHorizonteDeLaEnfermedadAtrasada() {
        Boletin parejo = boletin(null);
        assertEquals("", BoletinPdf.desfase(parejo));
        assertEquals("", BoletinPdf.avisoAtraso(parejo));
        Boletin.Seccion d = seccion("dengue", null);
        Boletin.Seccion l = seccion("leptospirosis", null);
        Boletin.Seccion atrasada = new Boletin.Seccion(l.enfermedad(), 2026, 44, 4, null, null, null, l.provincias(), l.serie(),
                l.comparacion(), l.desempeno());
        Boletin b = new Boletin(2026, 45, 3, List.of(d, atrasada), GEOJSON, parejo.generado());
        assertEquals(d.inicioPronostico(), atrasada.inicioPronostico());
        assertEquals(" (4 en leptospirosis, que va una semana atrasada, para que las dos enfermedades pronostiquen la misma semana)",
                BoletinPdf.desfase(b));
        assertEquals("Leptospirosis: datos hasta el 7 de noviembre", BoletinPdf.avisoAtraso(b));
    }

    @Test
    void comparaConLaSemanaAnteriorYConElAnioPasado() {
        Comparacion c = Comparacion.de(serie(), 2026, 45);
        assertEquals(750.0, c.casos());
        assertEquals(740.0, c.semanaAnterior());
        assertEquals(200.0, c.mismaSemanaAnioPasado());
        assertEquals(23850.0, c.acumulado());
        assertEquals(9000.0, c.acumuladoAnioPasado());
        assertEquals(1, c.semanasEstimadas());
        assertEquals(165.0, c.cambioAcumulado(), 1e-9);
    }

    @Test
    void losPuntosClaveYLaPlantillaSoloUsanCifrasDeLosHechos() {
        Boletin.Seccion s = seccion("dengue", null);
        List<String> puntos = TextoBoletin.puntosClave(s);
        assertEquals("Se notificaron 750 casos de dengue en el país la semana del 8 al 14 de noviembre de 2026, "
                + "1 % más que la semana anterior y 275 % más que la misma semana de 2025.", puntos.get(0));
        assertEquals("En lo que va de 2026 se acumulan 23 850 casos, 165 % más que a la misma fecha de 2025.", puntos.get(1));
        assertEquals("Para la semana del 29 de noviembre al 5 de diciembre de 2026, 1 provincia tiene riesgo alto de brote "
                + "y 1 riesgo medio; la de mayor probabilidad es Guayas (72,4 %).", puntos.get(2));
        String plantilla = TextoBoletin.plantilla(s);
        assertTrue(TextoExplicacion.soloCifrasDe(plantilla, TextoBoletin.hechos(s)), plantilla);
        assertTrue(TextoBoletin.hechos(s).contains("Comparación: los casos de la semana son 1 % más que la semana anterior"));
        assertTrue(plantilla.startsWith("Los casos de la semana son 1 % más que la semana anterior"), plantilla);
        assertTrue(TextoBoletin.comparaBien("889 casos, 32 % menos que a la misma fecha de 2025"));
        assertTrue(!TextoBoletin.comparaBien("889 casos, cifra inferior al 32% registrado"));
        assertTrue(TextoExplicacion.nivelCorrecto("Guayas tiene riesgo medio de un brote", "medio"));
        assertTrue(!TextoExplicacion.nivelCorrecto("Existe un alto riesgo de brote", "medio"));
        assertTrue(!TextoExplicacion.nivelCorrecto("Se espera un brote de dengue en Carchi", "bajo"));
        assertTrue(TextoExplicacion.nivelCorrecto("No se espera un brote de dengue en Carchi", "bajo"));
        assertTrue(TextoExplicacion.nivelCorrecto("Se espera un brote de dengue en Guayas", "alto"));
        // los miles pueden venir con punto, espacio o espacio duro
        assertTrue(TextoExplicacion.soloCifrasDe("54.385 casos", "54" + (char) 0xA0 + "385 casos"));
        assertTrue(TextoExplicacion.soloCifrasDe("1.520 casos y 95,1 %", "1520 casos, 95,1 %"));
        assertTrue(!TextoExplicacion.soloCifrasDe("54.386 casos", "54 385 casos"));
        assertTrue(TextoBoletin.confiabilidad(s.desempeno(), "dengue").contains("detectaron, 3 semanas antes, el 71 % de las semanas con brote de dengue. De cada 10 alertas de riesgo alto, la mitad"));
    }
}
