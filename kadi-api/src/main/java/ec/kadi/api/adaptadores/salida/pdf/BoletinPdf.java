package ec.kadi.api.adaptadores.salida.pdf;

import ec.kadi.api.dominio.Boletin;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.salida.GeneradorPdf;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Boletín semanal en PDF con Apache PDFBox. El mapa coroplético se dibuja en vectores a partir
 * del GeoJSON de PostGIS (sin imágenes), así el PDF pesa poco y se imprime nítido.
 */
public final class BoletinPdf implements GeneradorPdf {

    private static final float ANCHO = PDRectangle.A4.getWidth();
    private static final float ALTO = PDRectangle.A4.getHeight();
    private static final float MARGEN = 40;
    private static final float UTIL = ANCHO - 2 * MARGEN;

    // la marca es blanco y negro; el color queda solo para los niveles de riesgo
    private static final Color PRINCIPAL = new Color(0x0B, 0x0B, 0x0B);
    private static final Color TEXTO = new Color(0x1F, 0x29, 0x33);
    private static final Color GRIS = new Color(0x6B, 0x72, 0x80);
    private static final Color GRIS_CLARO = new Color(0xE5, 0xE7, 0xEB);
    private static final Color FONDO_FILA = new Color(0xF5, 0xF7, 0xF8);
    private static final Map<String, Color> NIVELES = Map.of(
            "alto", new Color(0xC6, 0x28, 0x28),
            "medio", new Color(0xF5, 0x9E, 0x0B),
            "bajo", new Color(0xC8, 0xE6, 0xC9));
    private static final Color SIN_DATO = new Color(0xD1, 0xD5, 0xDB);

    private static final Locale ES = Locale.forLanguageTag("es-EC");
    private static final DateTimeFormatter GENERADO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm", ES)
            .withZone(ZoneId.of("America/Guayaquil"));
    private static final String GALAPAGOS = "20";

    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public byte[] boletin(Boletin b) {
        try (PDDocument doc = new PDDocument()) {
            Fuentes f = new Fuentes(new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE));
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("KADI · Boletín epidemiológico semanal · " + capital(b.enfermedad()) + " · semana "
                    + b.semana() + " de " + b.anio());
            info.setAuthor("KADI");
            info.setSubject("Alerta temprana de " + b.enfermedad() + " en Ecuador");

            PDPage uno = new PDPage(PDRectangle.A4);
            doc.addPage(uno);
            try (PDPageContentStream cs = new PDPageContentStream(doc, uno)) {
                paginaResumen(new Lienzo(cs, f), b);
            }
            PDPage dos = new PDPage(PDRectangle.A4);
            doc.addPage(dos);
            try (PDPageContentStream cs = new PDPageContentStream(doc, dos)) {
                paginaDetalle(new Lienzo(cs, f), b);
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            doc.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el boletín", e);
        }
    }

    // ---------------------------------------------------------------- página 1

    private void paginaResumen(Lienzo l, Boletin b) throws IOException {
        l.rect(0, ALTO - 86, ANCHO, 86, PRINCIPAL);
        l.texto(MARGEN, ALTO - 44, l.f.negrita, 26, Color.WHITE, "KADI");
        l.texto(MARGEN, ALTO - 64, l.f.normal, 11, Color.WHITE, "Boletín epidemiológico semanal · Ecuador");
        l.textoDerecha(ANCHO - MARGEN, ALTO - 42, l.f.negrita, 18, Color.WHITE, capital(b.enfermedad()));
        l.textoDerecha(ANCHO - MARGEN, ALTO - 60, l.f.normal, 11, Color.WHITE,
                "Semana epidemiológica " + b.semana() + " de " + b.anio());
        if (b.inicio() != null && b.fin() != null) {
            DateTimeFormatter d = DateTimeFormatter.ofPattern("d MMM yyyy", ES);
            l.textoDerecha(ANCHO - MARGEN, ALTO - 75, l.f.normal, 9, Color.WHITE,
                    d.format(b.inicio()) + " – " + d.format(b.fin()));
        }

        float y = ALTO - 116;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Resumen");
        y = l.parrafo(MARGEN, y - 18, UTIL, l.f.normal, 10.5f, 14.5f, TEXTO, b.resumen());
        String fuente = Redaccion.OLLAMA.equals(b.fuenteResumen())
                ? "Redactado por " + b.modeloLenguaje() + " (Ollama, local) y verificado: cada cifra proviene de los datos de KADI."
                : "Texto generado a partir de los datos de KADI.";
        y = l.parrafo(MARGEN, y - 2, UTIL, l.f.cursiva, 7.5f, 10, GRIS, fuente);

        y -= 14;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Riesgo de brote a " + b.horizonte() + " semanas");
        float alturaMapa = 290;
        float baseMapa = y - 10 - alturaMapa;
        mapa(l, b, MARGEN, baseMapa, 320, alturaMapa);
        columnaRiesgo(l, b, MARGEN + 338, y - 22);

        y = baseMapa - 26;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Casos notificados en el país, últimas " + b.serie().size() + " semanas");
        float techo = y - 24;
        float altoGrafico = Math.min(170, techo - 62);
        grafico(l, b.serie(), MARGEN, techo - altoGrafico, UTIL, altoGrafico);
        pie(l, b, 1);
    }

    private void columnaRiesgo(Lienzo l, Boletin b, float x, float y) throws IOException {
        for (String nivel : List.of("alto", "medio", "bajo")) {
            l.rect(x, y - 2, 11, 11, NIVELES.get(nivel));
            l.texto(x + 17, y, l.f.normal, 10, TEXTO,
                    "Riesgo " + nivel + ": " + b.enNivel(nivel) + (b.enNivel(nivel) == 1 ? " provincia" : " provincias"));
            y -= 17;
        }
        if (b.desempeno() != null && b.desempeno().umbral() != null) {
            y = l.parrafo(x, y - 2, ANCHO - MARGEN - x, l.f.cursiva, 7.5f, 10, GRIS,
                    "Alto: probabilidad desde " + TextoExplicacion.porcentaje(b.desempeno().umbral())
                            + " (umbral de alerta); medio: desde la mitad del umbral.");
        }
        y -= 14;
        l.texto(x, y, l.f.negrita, 10.5f, PRINCIPAL, "Mayor probabilidad de brote");
        y -= 17;
        for (RiesgoProvincia p : b.provincias().stream().limit(10).toList()) {
            l.circulo(x + 4, y + 3, 3.5f, NIVELES.getOrDefault(p.nivel(), SIN_DATO));
            l.texto(x + 13, y, l.f.normal, 9.5f, TEXTO, p.ranking() + ". " + p.provincia());
            l.textoDerecha(ANCHO - MARGEN, y, l.f.negrita, 9.5f, TEXTO, TextoExplicacion.porcentaje(p.probabilidad()));
            y -= 15;
        }
    }

    /** Mapa coroplético: Ecuador continental y Galápagos en un recuadro. */
    private void mapa(Lienzo l, Boletin b, float x, float y, float ancho, float alto) throws IOException {
        Map<String, RiesgoProvincia> porCodigo = new HashMap<>();
        b.provincias().forEach(p -> porCodigo.put(p.codProvincia(), p));
        List<JsonNode> continente = new ArrayList<>();
        List<JsonNode> islas = new ArrayList<>();
        for (JsonNode f : json.readTree(b.geojson()).path("features")) {
            (GALAPAGOS.equals(f.path("id").asText()) ? islas : continente).add(f);
        }
        // el continente se corre a la derecha y Galápagos va arriba a la izquierda, sobre el océano
        float corrimiento = 64;
        Proyeccion pc = Proyeccion.ajustar(continente, x + corrimiento, y, ancho - corrimiento, alto);
        dibujar(l, continente, pc, porCodigo, 0.5f);
        for (JsonNode f : continente) {
            RiesgoProvincia p = porCodigo.get(f.path("id").asText());
            if (p != null && p.ranking() <= 5) {
                float[] c = pc.punto(f.path("properties").path("lon").asDouble(), f.path("properties").path("lat").asDouble());
                l.circulo(c[0], c[1], 6.5f, Color.WHITE);
                l.textoCentrado(c[0], c[1] - 3, l.f.negrita, 7.5f, TEXTO, String.valueOf(p.ranking()));
            }
        }
        if (!islas.isEmpty()) {
            float ai = 80;
            float hi = 58;
            float yi = y + alto - hi;
            l.marco(x, yi, ai, hi, GRIS_CLARO);
            Proyeccion pi = Proyeccion.ajustar(islas, x + 4, yi + 10, ai - 8, hi - 14);
            dibujar(l, islas, pi, porCodigo, 0.3f);
            l.texto(x + 4, yi + 2, l.f.normal, 6.5f, GRIS, "Galápagos");
        }
    }

    private static void dibujar(Lienzo l, List<JsonNode> features, Proyeccion p, Map<String, RiesgoProvincia> riesgo,
                                float borde) throws IOException {
        for (JsonNode f : features) {
            RiesgoProvincia r = riesgo.get(f.path("id").asText());
            Color color = r == null ? SIN_DATO : NIVELES.getOrDefault(r.nivel(), SIN_DATO);
            for (JsonNode poligono : f.path("geometry").path("coordinates")) {
                for (JsonNode anillo : poligono) {
                    boolean primero = true;
                    for (JsonNode punto : anillo) {
                        float[] c = p.punto(punto.get(0).asDouble(), punto.get(1).asDouble());
                        if (primero) {
                            l.cs.moveTo(c[0], c[1]);
                            primero = false;
                        } else {
                            l.cs.lineTo(c[0], c[1]);
                        }
                    }
                    l.cs.closePath();
                }
            }
            l.cs.setNonStrokingColor(color);
            l.cs.setStrokingColor(Color.WHITE);
            l.cs.setLineWidth(borde);
            l.cs.fillAndStrokeEvenOdd();
        }
    }

    /** Barras de casos semanales con el canal endémico nacional como línea punteada. */
    private void grafico(Lienzo l, List<PuntoSerie> serie, float x, float y, float ancho, float alto) throws IOException {
        if (serie.isEmpty()) {
            l.texto(x, y + alto / 2, l.f.cursiva, 9, GRIS, "Sin datos de casos para estas semanas.");
            return;
        }
        double maximo = 1;
        for (PuntoSerie p : serie) {
            maximo = Math.max(maximo, Math.max(valor(p.casos()), valor(p.umbral())));
        }
        maximo *= 1.15;
        float paso = ancho / serie.size();
        float barra = paso * 0.62f;
        l.linea(x, y, x + ancho, y, GRIS_CLARO, 0.8f);
        for (int i = 0; i < serie.size(); i++) {
            PuntoSerie p = serie.get(i);
            float bx = x + i * paso + (paso - barra) / 2;
            float h = (float) (valor(p.casos()) / maximo * alto);
            boolean ultima = i == serie.size() - 1;
            // la serie nacional no trae la marca de brote: se compara con el canal endémico sumado
            boolean enBrote = p.brote() != null ? p.brote() == 1
                    : p.casos() != null && p.umbral() != null && p.casos() > p.umbral();
            Color color = enBrote ? NIVELES.get("alto") : ultima ? PRINCIPAL : new Color(0x9C, 0xA3, 0xAF);
            if (p.casos() != null) {
                l.rect(bx, y, barra, Math.max(h, 0.8f), color);
                l.textoCentrado(bx + barra / 2, y + h + 3, ultima ? l.f.negrita : l.f.normal, 7, TEXTO,
                        TextoExplicacion.cifra(p.casos()));
            }
            l.textoCentrado(bx + barra / 2, y - 10, l.f.normal, 7, GRIS, "SE" + p.semana());
        }
        float[] guion = {3, 2};
        l.cs.setLineDashPattern(guion, 0);
        Float previo = null;
        float previoX = 0;
        for (int i = 0; i < serie.size(); i++) {
            Double u = serie.get(i).umbral();
            float ux = x + i * paso + paso / 2;
            if (u != null) {
                float uy = y + (float) (u / maximo * alto);
                if (previo != null) {
                    l.linea(previoX, previo, ux, uy, NIVELES.get("alto"), 1f);
                }
                previo = uy;
                previoX = ux;
            } else {
                previo = null;
            }
        }
        l.cs.setLineDashPattern(new float[0], 0);
        float ly = y - 24;
        l.rect(x, ly, 9, 7, NIVELES.get("alto"));
        l.texto(x + 13, ly, l.f.normal, 7.5f, GRIS, "semana en brote");
        l.linea(x + 90, ly + 3, x + 110, ly + 3, NIVELES.get("alto"), 1f);
        l.texto(x + 114, ly, l.f.normal, 7.5f, GRIS, "canal endémico nacional (umbral de brote)");
    }

    // ---------------------------------------------------------------- página 2

    private void paginaDetalle(Lienzo l, Boletin b) throws IOException {
        l.rect(0, ALTO - 44, ANCHO, 44, PRINCIPAL);
        l.texto(MARGEN, ALTO - 28, l.f.negrita, 13, Color.WHITE, "KADI");
        l.textoDerecha(ANCHO - MARGEN, ALTO - 28, l.f.normal, 10, Color.WHITE,
                capital(b.enfermedad()) + " · semana " + b.semana() + " de " + b.anio());

        float y = ALTO - 72;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Riesgo por provincia (pronóstico a " + b.horizonte() + " semanas)");
        y = tabla(l, b, y - 20);

        y -= 22;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Desempeño del modelo");
        y -= 16;
        Metrica m = b.desempeno();
        if (m == null) {
            y = l.parrafo(MARGEN, y, UTIL, l.f.cursiva, 9, 12, GRIS, "Sin métricas del modelo para este horizonte.");
        } else {
            y = l.parrafo(MARGEN, y, UTIL, l.f.normal, 9, 12, TEXTO,
                    "Prueba fuera de muestra con las semanas de 2025 y 2026 (el modelo se entrenó con 2020-2024 y se eligió "
                            + "con validación walk-forward). Modelo: " + m.modelo().replace('_', ' ')
                            + (m.configuracion() == null ? "" : " (" + m.configuracion() + ")") + ".");
            y -= 4;
            String[][] filas = {
                    {"AUC PR", decimal(m.aucPr()), "Recall (brotes anticipados)", porcentaje(m.recall())},
                    {"AUC ROC", decimal(m.aucRoc()), "Precisión de las alertas", porcentaje(m.precision())},
                    {"Episodios de brote detectados", m.detectados() + " de " + m.episodios(), "Semanas con alerta",
                            porcentaje(m.tasaAlertas())},
                    {"Anticipación media", m.anticipacionSemanas() == null ? "–"
                            : TextoExplicacion.cifra(m.anticipacionSemanas()) + " semanas", "Umbral de alerta",
                            porcentaje(m.umbral())}};
            for (String[] fila : filas) {
                l.texto(MARGEN, y, l.f.normal, 9, GRIS, fila[0]);
                l.textoDerecha(MARGEN + 240, y, l.f.negrita, 9, TEXTO, fila[1]);
                l.texto(MARGEN + 275, y, l.f.normal, 9, GRIS, fila[2]);
                l.textoDerecha(ANCHO - MARGEN, y, l.f.negrita, 9, TEXTO, fila[3]);
                y -= 14;
            }
        }

        y -= 14;
        l.texto(MARGEN, y, l.f.negrita, 13, PRINCIPAL, "Notas");
        y -= 16;
        String umbral = m == null || m.umbral() == null ? "su umbral de alerta"
                : "su umbral de alerta (" + TextoExplicacion.porcentaje(m.umbral()) + ")";
        y = l.parrafo(MARGEN, y, UTIL, l.f.normal, 8.5f, 11.5f, TEXTO,
                "Probabilidad: estimación del modelo de que la provincia esté en brote dentro de " + b.horizonte()
                        + " semanas, con los datos disponibles en la semana del boletín. Riesgo alto: la probabilidad supera "
                        + umbral + "; medio: supera la mitad de ese umbral. Brote: casos de la semana por encima del canal "
                        + "endémico de la provincia (percentil 75 de las mismas semanas en años anteriores).");
        y = l.parrafo(MARGEN, y - 5, UTIL, l.f.normal, 8.5f, 11.5f, TEXTO,
                "Fuentes: casos semanales de las Gacetas Epidemiológicas del MSP; lluvia de CHIRPS y Open-Meteo; "
                        + "temperatura y humedad de Open-Meteo; agua estancada estimada con radar Sentinel-1 (Google Earth "
                        + "Engine); población del INEC. Procesamiento en Hadoop, Spark y Kafka.");
        l.parrafo(MARGEN, y - 5, UTIL, l.f.cursiva, 8.5f, 11.5f, GRIS,
                "Este boletín es una herramienta de apoyo a la vigilancia epidemiológica y no reemplaza la investigación "
                        + "de campo ni la confirmación de laboratorio.");
        pie(l, b, 2);
    }

    private float tabla(Lienzo l, Boletin b, float y) throws IOException {
        float[] columnas = {MARGEN, MARGEN + 30, MARGEN + 230, MARGEN + 310, MARGEN + 405, MARGEN + 470};
        String[] titulos = {"#", "Provincia", "Casos", "Tasa x 100 mil", "Probabilidad", "Nivel"};
        float fila = 15.5f;
        l.rect(MARGEN - 4, y - 4, UTIL + 8, fila, GRIS_CLARO);
        for (int i = 0; i < titulos.length; i++) {
            boolean numero = i >= 2 && i <= 4;
            if (numero) {
                l.textoDerecha(columnas[i] + 60, y, l.f.negrita, 8.5f, TEXTO, titulos[i]);
            } else {
                l.texto(columnas[i], y, l.f.negrita, 8.5f, TEXTO, titulos[i]);
            }
        }
        y -= fila;
        int n = 0;
        for (RiesgoProvincia p : b.provincias()) {
            if (n++ % 2 == 1) {
                l.rect(MARGEN - 4, y - 4, UTIL + 8, fila, FONDO_FILA);
            }
            l.texto(columnas[0], y, l.f.normal, 8.5f, GRIS, String.valueOf(p.ranking()));
            l.texto(columnas[1], y, l.f.normal, 8.5f, TEXTO, p.provincia());
            l.textoDerecha(columnas[2] + 60, y, l.f.normal, 8.5f, TEXTO, p.casos() == null ? "–" : TextoExplicacion.cifra(p.casos()));
            l.textoDerecha(columnas[3] + 60, y, l.f.normal, 8.5f, TEXTO,
                    p.tasa100k() == null ? "–" : TextoExplicacion.cifra(p.tasa100k()));
            l.textoDerecha(columnas[4] + 60, y, l.f.negrita, 8.5f, TEXTO, TextoExplicacion.porcentaje(p.probabilidad()));
            Color c = NIVELES.getOrDefault(p.nivel(), SIN_DATO);
            l.rect(columnas[5], y - 2.5f, 46, 11, c);
            l.textoCentrado(columnas[5] + 23, y, l.f.negrita, 7.5f, "bajo".equals(p.nivel()) ? TEXTO : Color.WHITE, p.nivel());
            y -= fila;
        }
        return y;
    }

    private void pie(Lienzo l, Boletin b, int pagina) throws IOException {
        l.linea(MARGEN, 34, ANCHO - MARGEN, 34, GRIS_CLARO, 0.6f);
        l.texto(MARGEN, 22, l.f.normal, 7, GRIS, "KADI · Sistema de alerta temprana de dengue y leptospirosis · Generado el "
                + GENERADO.format(b.generado()));
        l.textoDerecha(ANCHO - MARGEN, 22, l.f.normal, 7, GRIS, "Página " + pagina + " de 2");
    }

    private static double valor(Double d) {
        return d == null ? 0 : d;
    }

    private static String decimal(Double d) {
        return d == null ? "–" : String.format(ES, "%.3f", d);
    }

    private static String porcentaje(Double d) {
        return d == null ? "–" : TextoExplicacion.porcentaje(d);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---------------------------------------------------------------- utilidades de dibujo

    private record Fuentes(PDFont normal, PDFont negrita, PDFont cursiva) {
    }

    /** Equirectangular con corrección del coseno de la latitud, centrada en el recuadro. */
    private record Proyeccion(double lonMin, double latMin, double escala, double coseno, float x0, float y0) {

        static Proyeccion ajustar(List<JsonNode> features, float x, float y, float ancho, float alto) {
            double lonMin = Double.MAX_VALUE;
            double lonMax = -Double.MAX_VALUE;
            double latMin = Double.MAX_VALUE;
            double latMax = -Double.MAX_VALUE;
            for (JsonNode f : features) {
                for (JsonNode poligono : f.path("geometry").path("coordinates")) {
                    for (JsonNode anillo : poligono) {
                        for (JsonNode p : anillo) {
                            lonMin = Math.min(lonMin, p.get(0).asDouble());
                            lonMax = Math.max(lonMax, p.get(0).asDouble());
                            latMin = Math.min(latMin, p.get(1).asDouble());
                            latMax = Math.max(latMax, p.get(1).asDouble());
                        }
                    }
                }
            }
            double coseno = Math.cos(Math.toRadians((latMin + latMax) / 2));
            double anchoGeo = Math.max((lonMax - lonMin) * coseno, 1e-9);
            double altoGeo = Math.max(latMax - latMin, 1e-9);
            double escala = Math.min(ancho / anchoGeo, alto / altoGeo);
            float x0 = (float) (x + (ancho - anchoGeo * escala) / 2);
            float y0 = (float) (y + (alto - altoGeo * escala) / 2);
            return new Proyeccion(lonMin, latMin, escala, coseno, x0, y0);
        }

        float[] punto(double lon, double lat) {
            return new float[] {(float) (x0 + (lon - lonMin) * coseno * escala), (float) (y0 + (lat - latMin) * escala)};
        }
    }

    /** Envoltorio del content stream con texto que solo usa caracteres de la fuente. */
    private static final class Lienzo {

        final PDPageContentStream cs;
        final Fuentes f;

        Lienzo(PDPageContentStream cs, Fuentes f) {
            this.cs = cs;
            this.f = f;
        }

        void texto(float x, float y, PDFont fuente, float tam, Color color, String s) throws IOException {
            cs.beginText();
            cs.setFont(fuente, tam);
            cs.setNonStrokingColor(color);
            cs.newLineAtOffset(x, y);
            cs.showText(seguro(fuente, s));
            cs.endText();
        }

        void textoDerecha(float x, float y, PDFont fuente, float tam, Color color, String s) throws IOException {
            texto(x - ancho(fuente, tam, s), y, fuente, tam, color, s);
        }

        void textoCentrado(float x, float y, PDFont fuente, float tam, Color color, String s) throws IOException {
            texto(x - ancho(fuente, tam, s) / 2, y, fuente, tam, color, s);
        }

        /** Escribe un párrafo con ajuste de línea y devuelve la coordenada y siguiente. */
        float parrafo(float x, float y, float ancho, PDFont fuente, float tam, float interlinea, Color color, String s)
                throws IOException {
            if (s == null || s.isBlank()) {
                return y;
            }
            for (String parte : s.split("\\R")) {
                StringBuilder linea = new StringBuilder();
                for (String palabra : parte.trim().split("\\s+")) {
                    String prueba = linea.isEmpty() ? palabra : linea + " " + palabra;
                    if (ancho(fuente, tam, prueba) > ancho && !linea.isEmpty()) {
                        texto(x, y, fuente, tam, color, linea.toString());
                        y -= interlinea;
                        linea = new StringBuilder(palabra);
                    } else {
                        linea = new StringBuilder(prueba);
                    }
                }
                if (!linea.isEmpty()) {
                    texto(x, y, fuente, tam, color, linea.toString());
                    y -= interlinea;
                }
            }
            return y;
        }

        void rect(float x, float y, float ancho, float alto, Color color) throws IOException {
            cs.setNonStrokingColor(color);
            cs.addRect(x, y, ancho, alto);
            cs.fill();
        }

        void marco(float x, float y, float ancho, float alto, Color color) throws IOException {
            cs.setStrokingColor(color);
            cs.setLineWidth(0.6f);
            cs.addRect(x, y, ancho, alto);
            cs.stroke();
        }

        void linea(float x1, float y1, float x2, float y2, Color color, float grosor) throws IOException {
            cs.setStrokingColor(color);
            cs.setLineWidth(grosor);
            cs.moveTo(x1, y1);
            cs.lineTo(x2, y2);
            cs.stroke();
        }

        void circulo(float cx, float cy, float r, Color color) throws IOException {
            float k = 0.552284749f * r;
            cs.setNonStrokingColor(color);
            cs.moveTo(cx + r, cy);
            cs.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
            cs.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
            cs.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
            cs.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
            cs.fill();
        }

        static float ancho(PDFont fuente, float tam, String s) throws IOException {
            return fuente.getStringWidth(seguro(fuente, s)) / 1000 * tam;
        }

        /** Reemplaza los caracteres que la fuente estándar no puede codificar (por ejemplo, emojis). */
        static String seguro(PDFont fuente, String s) {
            StringBuilder sb = new StringBuilder(s.length());
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                String c = new String(Character.toChars(cp));
                i += Character.charCount(cp);
                if (cp == '\t' || cp == ' ' || cp == ' ') {
                    sb.append(' ');
                    continue;
                }
                try {
                    fuente.encode(c);
                    sb.append(c);
                } catch (IllegalArgumentException | IOException e) {
                    sb.append(cp == '≥' ? ">=" : cp == '≤' ? "<=" : "");
                }
            }
            // un carácter quitado entre dos espacios no debe dejar un espacio doble
            return sb.toString().replaceAll(" {2,}", " ");
        }
    }
}
