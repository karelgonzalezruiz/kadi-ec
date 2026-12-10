package ec.kadi.api.adaptadores.salida.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ec.kadi.api.dominio.Boletin;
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
import java.time.LocalDate;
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

    static Boletin boletin(String resumen) {
        List<RiesgoProvincia> provincias = List.of(
                new RiesgoProvincia("09", "Guayas", "costa", 2026, 45, 3, 0.724, "alto", 1, null, 120.0, 2.6, 95.0, 80.0, 1.2),
                new RiesgoProvincia("17", "Pichincha", "sierra", 2026, 45, 3, 0.31, "medio", 2, null, 15.0, 0.4, 20.0, 30.0, 0.0),
                new RiesgoProvincia("20", "Galápagos", "insular", 2026, 45, 3, 0.05, "bajo", 3, null, null, null, null, null, null));
        List<PuntoSerie> serie = new ArrayList<>();
        for (int s = 34; s <= 45; s++) {
            serie.add(new PuntoSerie(2026, s, LocalDate.of(2026, 1, 1), 300.0 + s * 10, 500.0, s == 45 ? 1 : 0, s == 45 ? 3 : 1,
                    40.0, 5.0, 26.0, 80.0, 1.0, 0.5, "medio"));
        }
        Metrica m = new Metrica("dengue", 3, "regresion_logistica", "prueba", true, 0.64, 0.70, 0.58, 0.63, 0.67,
                0.86, 0.617, 30L, 22L, 13L, 400L, 0.24, 12, 10, 2.3, "regParam=0.05, elasticNet=0.0");
        return new Boletin("dengue", 3, 2026, 45, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 7), resumen,
                "ollama", "qwen3.5:4b-q8_0", provincias, serie, GEOJSON, m, Instant.parse("2026-12-10T05:00:00Z"));
    }

    @Test
    void generaDosPaginasConTextoExtraibleYSinRomperseConEmojis() throws Exception {
        byte[] pdf = new BoletinPdf().boletin(boletin("Guayas sigue en riesgo alto 🔴 con 72,4 % de probabilidad ≥ umbral."));

        Path dir = Files.createDirectories(Path.of("build", "boletin-prueba"));
        Files.write(dir.resolve("boletin.pdf"), pdf);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertEquals(2, doc.getNumberOfPages());
            String texto = new PDFTextStripper().getText(doc);
            assertTrue(texto.contains("Semana epidemiológica 45 de 2026"), texto);
            assertTrue(texto.contains("Guayas sigue en riesgo alto con 72,4 % de probabilidad >= umbral."), texto);
            assertTrue(texto.contains("Pichincha"));
            assertTrue(texto.contains("Desempeño del modelo"));
            PDFRenderer render = new PDFRenderer(doc);
            for (int i = 0; i < 2; i++) {
                BufferedImage img = render.renderImageWithDPI(i, 90);
                ImageIO.write(img, "png", new File(dir.toFile(), "pagina-" + (i + 1) + ".png"));
            }
        }
    }

    @Test
    void laPlantillaDelResumenSoloUsaCifrasDeLosHechos() {
        Boletin b = boletin(null);
        String plantilla = TextoBoletin.plantilla(b);
        assertTrue(plantilla.startsWith("En la semana epidemiológica 45 de 2026 (del 1 de noviembre al 7 de noviembre) "
                + "se notificaron 750 casos de dengue en el país, frente a 740 la semana anterior."), plantilla);
        assertTrue(TextoExplicacion.soloCifrasDe(plantilla, TextoBoletin.hechos(b)));
        assertTrue(TextoBoletin.hechos(b).contains("Cambio frente a la semana anterior: subida de 1,4 %"));
    }
}
