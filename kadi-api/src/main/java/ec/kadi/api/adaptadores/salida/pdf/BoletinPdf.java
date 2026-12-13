package ec.kadi.api.adaptadores.salida.pdf;

import ec.kadi.api.dominio.Boletin;
import ec.kadi.api.dominio.Comparacion;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.TextoBoletin;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.salida.GeneradorPdf;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Collator;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Boletín epidemiológico semanal en PDF con Apache PDFBox: la carátula, una página por enfermedad (puntos
 * clave, comparaciones, análisis, mapa, tendencia, qué hacer y confiabilidad) y una página final
 * con la tabla de las 24 provincias y las notas metodológicas. El logotipo y los mapas se
 * dibujan en vectores; las fuentes (IBM Plex Sans, Michroma y, en la carátula, Geist; licencia OFL) van incrustadas.
 */
public final class BoletinPdf implements GeneradorPdf {

    private static final float ANCHO = PDRectangle.A4.getWidth();
    private static final float ALTO = PDRectangle.A4.getHeight();
    private static final float MARGEN = 40;
    private static final float UTIL = ANCHO - 2 * MARGEN;
    private static final float BANDA = 74;
    /** Lo más abajo que llega el contenido, sobre el pie de página. */
    private static final float FONDO_UTIL = 44;

    // la marca es blanco y negro; el color queda solo para los niveles de riesgo
    private static final Color PRINCIPAL = new Color(0x0B, 0x0B, 0x0B);
    private static final Color TEXTO = new Color(0x1F, 0x29, 0x33);
    private static final Color GRIS = new Color(0x6B, 0x72, 0x80);
    private static final Color GRIS_MEDIO = new Color(0x9C, 0xA3, 0xAF);
    private static final Color GRIS_CLARO = new Color(0xE5, 0xE7, 0xEB);
    private static final Color FONDO = new Color(0xF4, 0xF5, 0xF7);
    private static final Color SOBRE_NEGRO = new Color(0xC9, 0xCD, 0xD3);
    private static final Map<String, Color> NIVELES = Map.of(
            "alto", new Color(0xC6, 0x28, 0x28),
            "medio", new Color(0xF5, 0x9E, 0x0B),
            "bajo", new Color(0xC8, 0xE6, 0xC9));
    private static final Color SIN_DATO = new Color(0xD1, 0xD5, 0xDB);

    private static final ZoneId ECUADOR = ZoneId.of("America/Guayaquil");
    private static final String GALAPAGOS = "20";
    private static final int ESPACIO_FIJO = 0x00A0;
    private static final String[] MESES_CORTOS = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct",
            "nov", "dic"};
    private static final Map<String, String> MODELOS = Map.of(
            "regresion_logistica", "regresión logística",
            "random_forest", "bosque aleatorio",
            "gbt", "árboles potenciados (GBT)");

    private static final byte[] PLEX = recurso("/fuentes/IBMPlexSans-Regular.ttf");
    private static final byte[] PLEX_SEMI = recurso("/fuentes/IBMPlexSans-SemiBold.ttf");
    private static final byte[] PLEX_CURSIVA = recurso("/fuentes/IBMPlexSans-Italic.ttf");
    private static final byte[] MICHROMA = recurso("/fuentes/Michroma-Regular.ttf");
    private static final byte[] GEIST = recurso("/fuentes/Geist-Regular.ttf");
    private static final byte[] GEIST_MEDIA = recurso("/fuentes/Geist-Medium.ttf");

    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public byte[] boletin(Boletin b) {
        try (PDDocument doc = new PDDocument()) {
            Fuentes f = new Fuentes(fuente(doc, PLEX), fuente(doc, PLEX_SEMI), fuente(doc, PLEX_CURSIVA),
                    fuente(doc, MICHROMA));
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("KADI · Boletín epidemiológico semanal N.º " + numero(b));
            info.setAuthor("KADI · Sistema de alerta temprana de dengue y leptospirosis");
            info.setSubject("Dengue y leptospirosis en el Ecuador, semana " + TextoExplicacion.rango(b.inicio()));

            PDPage caratula = new PDPage(PDRectangle.A4);
            doc.addPage(caratula);
            try (PDPageContentStream cs = new PDPageContentStream(doc, caratula)) {
                caratula(new Lienzo(cs, f), b, fuente(doc, GEIST), fuente(doc, GEIST_MEDIA));
            }

            // la carátula cuenta como página 1, aunque no lleva número
            int total = b.secciones().size() + 2;
            int pagina = 2;
            for (Boletin.Seccion s : b.secciones()) {
                PDPage p = new PDPage(PDRectangle.A4);
                doc.addPage(p);
                try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                    Lienzo l = new Lienzo(cs, f);
                    encabezado(l, b);
                    paginaEnfermedad(l, b, s);
                    pie(l, b, pagina++, total);
                }
            }
            PDPage p = new PDPage(PDRectangle.A4);
            doc.addPage(p);
            try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                Lienzo l = new Lienzo(cs, f);
                encabezado(l, b);
                paginaNacional(l, b);
                pie(l, b, pagina, total);
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            doc.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el boletín", e);
        }
    }

    // ---------------------------------------------------------------- carátula

    /**
     * Carátula negra como la web: la K a todo el ancho, el título y la semana. La landing dibuja esta misma carátula
     * en {@code kadi-web/src/componentes/marca/Caratula.tsx}; las medidas deben coincidir.
     */
    private void caratula(Lienzo l, Boletin b, PDFont normal, PDFont media) throws IOException {
        float margen = 48;
        Color gris = new Color(0xA1, 0xA1, 0xA1);
        l.rect(-2, -2, ANCHO + 4, ALTO + 4, Color.BLACK);
        Marca.LETRAS.dibujar(l.cs, margen, ALTO - 62, 14, Color.WHITE);
        l.textoDerecha(ANCHO - margen, ALTO - 61, normal, 14, gris, "N.º " + numero(b));

        float anchoK = ANCHO - 2 * margen;
        float altoK = anchoK / Marca.ISOTIPO.ancho(1);
        Marca.ISOTIPO.dibujarMetal(l.cs, margen, ALTO - 126 - altoK, altoK);

        float tam = 68;
        // el primer trazo de la letra queda en el margen, no su espacio en blanco
        float x = margen - 4;
        l.cs.setCharacterSpacing(-0.045f * tam);
        l.texto(x, ALTO - 572, media, tam, Color.WHITE, "Boletín");
        l.texto(x, ALTO - 638, media, tam, Color.WHITE, "epidemiológico");
        l.texto(x, ALTO - 704, media, tam, gris, "semanal");
        l.cs.setCharacterSpacing(0);

        // si una enfermedad va atrasada se agrega una línea, y las de arriba suben para conservar el margen
        String aviso = avisoAtraso(b);
        float y = ALTO - (aviso.isEmpty() ? 772 : 752);
        l.texto(margen, y, normal, 14, Color.WHITE, "Semana " + b.semana() + ", " + TextoExplicacion.rango(b.inicio()));
        l.texto(margen, y - 20, normal, 14, gris, "Dengue y leptospirosis en las 24 provincias del Ecuador");
        if (!aviso.isEmpty()) {
            l.texto(margen, y - 40, normal, 14, gris, aviso);
        }
    }

    /** "Leptospirosis: datos hasta el 28 de noviembre" si su gaceta va atrás de la semana del boletín; si no, vacío. */
    static String avisoAtraso(Boletin b) {
        return b.secciones().stream()
                .filter(s -> s.inicio().isBefore(b.inicio()))
                .map(s -> s.enfermedad().substring(0, 1).toUpperCase(Locale.ROOT) + s.enfermedad().substring(1)
                        + ": datos hasta el " + TextoExplicacion.diaYMes(s.fin()))
                .findFirst().orElse("");
    }

    // ---------------------------------------------------------------- encabezado y pie

    private void encabezado(Lienzo l, Boletin b) throws IOException {
        l.rect(0, ALTO - BANDA, ANCHO, BANDA, PRINCIPAL);
        Marca.LOGO.dibujar(l.cs, MARGEN, ALTO - 44, 22, Color.WHITE);
        l.texto(MARGEN, ALTO - 60, l.f.normal, 7.5f, SOBRE_NEGRO, "Sistema de alerta temprana · Ecuador");
        float x = ANCHO - MARGEN;
        l.textoDerecha(x, ALTO - 27, l.f.titulo, 8.5f, Color.WHITE, "BOLETÍN EPIDEMIOLÓGICO SEMANAL");
        l.textoDerecha(x, ALTO - 41, l.f.negrita, 9, Color.WHITE, "N.º " + numero(b));
        l.textoDerecha(x, ALTO - 53, l.f.normal, 8, SOBRE_NEGRO,
                "Semana epidemiológica " + b.semana() + ", " + TextoExplicacion.rango(b.inicio()));
        l.textoDerecha(x, ALTO - 64, l.f.normal, 8, SOBRE_NEGRO,
                "Emitido el " + TextoExplicacion.fecha(LocalDate.ofInstant(b.generado(), ECUADOR)));
    }

    private void pie(Lienzo l, Boletin b, int pagina, int total) throws IOException {
        l.linea(MARGEN, 36, ANCHO - MARGEN, 36, GRIS_CLARO, 0.6f);
        Marca.ISOTIPO.dibujar(l.cs, MARGEN, 20, 9, PRINCIPAL);
        float x = MARGEN + Marca.ISOTIPO.ancho(9) + 6;
        l.texto(x, 21.5f, l.f.normal, 7, GRIS, "KADI · Sistema de alerta temprana de dengue y leptospirosis · Boletín N.º "
                + numero(b));
        l.textoDerecha(ANCHO - MARGEN, 21.5f, l.f.normal, 7, GRIS, "Página " + pagina + " de " + total);
    }

    // ---------------------------------------------------------------- página de cada enfermedad

    private void paginaEnfermedad(Lienzo l, Boletin b, Boletin.Seccion s) throws IOException {
        float y = ALTO - BANDA - 32;
        l.texto(MARGEN, y, l.f.titulo, 16, PRINCIPAL, s.enfermedad().toUpperCase(Locale.ROOT));
        l.textoDerecha(ANCHO - MARGEN, y + 1, l.f.normal, 8.5f, GRIS, "Datos de la semana " + TextoExplicacion.rango(s.inicio()));
        l.linea(MARGEN, y - 8, ANCHO - MARGEN, y - 8, PRINCIPAL, 0.8f);

        y -= 24;
        l.texto(MARGEN, y, l.f.negrita, 10.5f, PRINCIPAL, "Puntos clave");
        y -= 14;
        for (String frase : TextoBoletin.puntosClave(s)) {
            l.rect(MARGEN + 1, y + 2.5f, 3.5f, 3.5f, PRINCIPAL);
            y = l.parrafo(MARGEN + 11, y, UTIL - 11, l.f.normal, 9, 12, TEXTO, frase) - 2;
        }

        y -= 5;
        y = indicadores(l, s, y);

        y -= 15;
        l.texto(MARGEN, y, l.f.negrita, 10.5f, PRINCIPAL, "Análisis");
        y = l.parrafo(MARGEN, y - 14, UTIL, l.f.normal, 9, 12, TEXTO, s.resumen());
        String fuente = Redaccion.OLLAMA.equals(s.fuenteResumen())
                ? "Redactado por " + s.modeloLenguaje() + " (Ollama, en el servidor de KADI) y verificado: cada cifra del texto proviene de los datos."
                : "Texto armado con los datos de KADI.";
        y = l.parrafo(MARGEN, y - 1, UTIL, l.f.cursiva, 7, 9, GRIS, fuente);

        // figura 1: mapa y provincias con más riesgo; el mapa toma el alto que deja libre el resto de la página
        y -= 10;
        String pieMapa = "Figura 1. Probabilidad de brote de " + s.enfermedad() + " por provincia para la semana "
                + TextoExplicacion.rango(s.inicioPronostico()) + ". Los números señalan las cinco provincias "
                + "con mayor probabilidad. Fuente: KADI, con casos del MSP, lluvia de CHIRPS, clima "
                + "de Open-Meteo y agua estancada de Sentinel-1.";
        Lienzo medidor = l.medidor();
        float altoPie = -medidor.parrafo(MARGEN, 0, UTIL, l.f.cursiva, 7, 9, GRIS, pieMapa);
        float altoInferior = -parteInferior(medidor, s, 0);
        float altoMapa = Math.max(140, Math.min(178, y - 12 - altoPie - altoInferior - FONDO_UTIL));
        float baseMapa = y - altoMapa;
        mapa(l, b.geojson(), s.provincias(), MARGEN, baseMapa, 262, altoMapa);
        columnaRiesgo(l, s, MARGEN + 282, y - 8, altoMapa);
        y = l.parrafo(MARGEN, baseMapa - 12, UTIL, l.f.cursiva, 7, 9, GRIS, pieMapa);
        parteInferior(l, s, y);
    }

    /** Figura 2, qué hacer según el nivel y confiabilidad; devuelve la coordenada y final. */
    private float parteInferior(Lienzo l, Boletin.Seccion s, float y) throws IOException {
        // figura 2: casos nacionales de las últimas semanas
        y -= 8;
        float altoGrafico = 54;
        if (!l.medir) {
            grafico(l, s.serie(), MARGEN, y - 9 - altoGrafico, UTIL, altoGrafico);
        }
        y = l.parrafo(MARGEN, y - altoGrafico - 30, UTIL, l.f.cursiva, 7, 9, GRIS,
                "Figura 2. Casos de " + s.enfermedad() + " notificados en el país por semana (fecha de inicio). Rojo: más "
                        + "casos de lo normal para la época; negro: semana de los datos, sin brote; rayas y *: cifra estimada (sin gaceta del MSP); línea punteada: "
                        + "nivel normal para la época. Fuente: Gacetas epidemiológicas del MSP.");

        y -= 10;
        l.texto(MARGEN, y, l.f.negrita, 10.5f, PRINCIPAL, "Qué hacer según el nivel de riesgo");
        y -= 13;
        for (String nivel : List.of("alto", "medio", "bajo")) {
            List<String> nombres = s.provincias().stream().filter(p -> nivel.equals(p.nivel()))
                    .map(RiesgoProvincia::provincia).toList();
            l.rect(MARGEN, y - 0.5f, 8, 8, NIVELES.get(nivel));
            String quienes = nombres.isEmpty() ? "ninguna provincia"
                    : nombres.size() <= 4 ? unir(nombres) : String.join(", ", nombres.subList(0, 3)) + " y " + (nombres.size() - 3) + " más";
            String titulo = "Riesgo " + nivel + " (" + quienes + "): ";
            l.texto(MARGEN + 13, y, l.f.negrita, 8, TEXTO, titulo);
            y = l.parrafoSangria(MARGEN + 13, y, UTIL - 13, Lienzo.ancho(l.f.negrita, 8, titulo), l.f.normal, 8, 10.5f,
                    TEXTO, TextoBoletin.recomendacion(s.enfermedad(), nivel)) - 2;
        }

        y -= 6;
        l.texto(MARGEN, y, l.f.negrita, 10.5f, PRINCIPAL, "Confiabilidad del pronóstico");
        return l.parrafo(MARGEN, y - 13, UTIL, l.f.normal, 8, 10.5f, TEXTO,
                TextoBoletin.confiabilidad(s.desempeno(), s.enfermedad()));
    }

    /** Cuatro recuadros: casos de la semana, cambio semanal, cambio anual y acumulado del año. */
    private float indicadores(Lienzo l, Boletin.Seccion s, float y) throws IOException {
        Comparacion c = s.comparacion();
        float separacion = 8;
        float ancho = (UTIL - 3 * separacion) / 4;
        float alto = 41;
        String casosNota = c.estimada() ? "cifra estimada (sin gaceta del MSP)"
                : c.provinciasEnBrote() == null ? "" : c.provinciasEnBrote()
                        + (c.provinciasEnBrote() == 1 ? " provincia en brote" : " provincias en brote");
        String[][] datos = {
                {"Casos de la semana", c.casos() == null ? "–" : TextoBoletin.entero(c.casos()) + (c.estimada() ? "*" : ""),
                        casosNota},
                {"Frente a la semana anterior", signo(c.cambioSemanal()),
                        c.semanaAnterior() == null ? "sin dato" : TextoBoletin.entero(c.semanaAnterior())
                                + (c.anteriorEstimada() ? " casos (estimado)" : " casos")},
                {"Frente a la misma semana de " + (c.anio() - 1), signo(c.cambioAnual()),
                        c.mismaSemanaAnioPasado() == null ? "sin dato" : TextoBoletin.entero(c.mismaSemanaAnioPasado())
                                + (c.pasadaEstimada() ? " casos (estimado)" : " casos")},
                {"Acumulado de " + c.anio(), c.acumulado() == null ? "–" : TextoBoletin.entero(c.acumulado()),
                        c.cambioAcumulado() == null ? "" : signo(c.cambioAcumulado()) + " frente a " + (c.anio() - 1)}};
        for (int i = 0; i < datos.length; i++) {
            float x = MARGEN + i * (ancho + separacion);
            l.rect(x, y - alto, ancho, alto, FONDO);
            l.rect(x, y - alto, 2, alto, PRINCIPAL);
            l.texto(x + 9, y - 11, l.f.normal, 7, GRIS, datos[i][0]);
            l.texto(x + 9, y - 27, l.f.negrita, 14, PRINCIPAL, datos[i][1]);
            l.texto(x + 9, y - 36.5f, l.f.normal, 6.5f, GRIS, datos[i][2]);
        }
        return y - alto;
    }

    private void columnaRiesgo(Lienzo l, Boletin.Seccion s, float x, float y, float alto)
            throws IOException {
        float piso = y - alto + 4;
        float ancho = ANCHO - MARGEN - x;
        l.texto(x, y, l.f.normal, 7.5f, GRIS, "Riesgo de brote para la semana");
        y = l.parrafo(x, y - 11, ancho, l.f.negrita, 9, 11.5f, PRINCIPAL,
                capital(TextoExplicacion.rango(s.inicioPronostico())));
        y -= 4;
        for (String nivel : List.of("alto", "medio", "bajo")) {
            long n = s.enNivel(nivel);
            l.rect(x, y - 1.5f, 9, 9, NIVELES.get(nivel));
            l.texto(x + 15, y, l.f.normal, 8.5f, TEXTO, "Riesgo " + nivel);
            l.textoDerecha(ANCHO - MARGEN, y, l.f.negrita, 8.5f, TEXTO, n + (n == 1 ? " provincia" : " provincias"));
            y -= 13;
        }
        y -= 6;
        l.texto(x, y, l.f.negrita, 8.5f, PRINCIPAL, "Mayor probabilidad de brote");
        y -= 4;
        l.linea(x, y, ANCHO - MARGEN, y, GRIS_CLARO, 0.6f);
        y -= 11;
        for (RiesgoProvincia p : s.provincias().stream().limit(7).toList()) {
            if (y < piso) {
                break;
            }
            l.circulo(x + 3.5f, y + 3, 3.2f, NIVELES.getOrDefault(p.nivel(), SIN_DATO));
            l.texto(x + 12, y, l.f.normal, 8.5f, TEXTO, p.ranking() + ". " + p.provincia());
            l.textoDerecha(ANCHO - MARGEN, y, l.f.negrita, 8.5f, TEXTO, TextoExplicacion.porcentaje(p.probabilidad()));
            y -= 12;
        }
    }

    /** Mapa coroplético: Ecuador continental y Galápagos en un recuadro. */
    private void mapa(Lienzo l, String geojson, List<RiesgoProvincia> provincias, float x, float y, float ancho, float alto)
            throws IOException {
        Map<String, RiesgoProvincia> porCodigo = new HashMap<>();
        provincias.forEach(p -> porCodigo.put(p.codProvincia(), p));
        List<JsonNode> continente = new ArrayList<>();
        List<JsonNode> islas = new ArrayList<>();
        for (JsonNode f : json.readTree(geojson).path("features")) {
            (GALAPAGOS.equals(f.path("id").asText()) ? islas : continente).add(f);
        }
        // el continente se corre a la derecha y Galápagos va arriba a la izquierda, sobre el océano
        float corrimiento = 58;
        Proyeccion pc = Proyeccion.ajustar(continente, x + corrimiento, y, ancho - corrimiento, alto);
        dibujar(l, continente, pc, porCodigo, 0.5f);
        for (JsonNode f : continente) {
            RiesgoProvincia p = porCodigo.get(f.path("id").asText());
            if (p != null && p.ranking() <= 5) {
                float[] c = pc.punto(f.path("properties").path("lon").asDouble(), f.path("properties").path("lat").asDouble());
                l.circulo(c[0], c[1], 6, Color.WHITE);
                l.textoCentrado(c[0], c[1] - 2.6f, l.f.negrita, 7, TEXTO, String.valueOf(p.ranking()));
            }
        }
        if (!islas.isEmpty()) {
            float ai = 74;
            float hi = 52;
            float yi = y + alto - hi;
            l.marco(x, yi, ai, hi, GRIS_CLARO);
            Proyeccion pi = Proyeccion.ajustar(islas, x + 4, yi + 10, ai - 8, hi - 14);
            dibujar(l, islas, pi, porCodigo, 0.3f);
            l.texto(x + 4, yi + 2.5f, l.f.normal, 6, GRIS, "Galápagos");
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

    /** Barras de casos semanales con el nivel normal para la época (canal endémico) punteado. */
    private void grafico(Lienzo l, List<PuntoSerie> serie, float x, float y, float ancho, float alto) throws IOException {
        if (serie.isEmpty()) {
            l.texto(x, y + alto / 2, l.f.cursiva, 8.5f, GRIS, "Sin datos de casos para estas semanas.");
            return;
        }
        double maximo = 1;
        for (PuntoSerie p : serie) {
            maximo = Math.max(maximo, Math.max(valor(p.casos()), valor(p.umbral())));
        }
        maximo *= 1.18;
        float paso = ancho / serie.size();
        float barra = paso * 0.6f;
        l.linea(x, y, x + ancho, y, GRIS_CLARO, 0.8f);
        for (int i = 0; i < serie.size(); i++) {
            PuntoSerie p = serie.get(i);
            float bx = x + i * paso + (paso - barra) / 2;
            float h = (float) (valor(p.casos()) / maximo * alto);
            boolean ultima = i == serie.size() - 1;
            boolean estimada = Boolean.TRUE.equals(p.estimada());
            // la serie nacional no trae la marca de brote: se compara con el canal endémico sumado
            boolean enBrote = p.brote() != null ? p.brote() == 1
                    : p.casos() != null && p.umbral() != null && p.casos() > p.umbral();
            Color color = enBrote ? NIVELES.get("alto") : ultima ? PRINCIPAL : GRIS_MEDIO;
            if (p.casos() != null) {
                float hb = Math.max(h, 0.8f);
                l.rect(bx, y, barra, hb, color);
                if (estimada) {
                    l.rayas(bx, y, barra, hb);
                }
                l.textoCentrado(bx + barra / 2, y + h + 3, ultima ? l.f.negrita : l.f.normal, 6.5f, TEXTO,
                        TextoBoletin.entero(p.casos()) + (estimada ? "*" : ""));
            }
            LocalDate inicio = p.inicio() != null ? p.inicio() : Semana.inicioDe(p.anio(), p.semana());
            l.textoCentrado(bx + barra / 2, y - 9, l.f.normal, 6.5f, GRIS, corto(inicio));
        }
        l.cs.setLineDashPattern(new float[] {3, 2}, 0);
        Float previo = null;
        float previoX = 0;
        for (int i = 0; i < serie.size(); i++) {
            Double u = serie.get(i).umbral();
            float ux = x + i * paso + paso / 2;
            if (u != null) {
                float uy = y + (float) (u / maximo * alto);
                if (previo != null) {
                    l.linea(previoX, previo, ux, uy, NIVELES.get("alto"), 0.9f);
                }
                previo = uy;
                previoX = ux;
            } else {
                previo = null;
            }
        }
        l.cs.setLineDashPattern(new float[0], 0);
    }

    // ---------------------------------------------------------------- página nacional

    private void paginaNacional(Lienzo l, Boletin b) throws IOException {
        float y = ALTO - BANDA - 32;
        l.texto(MARGEN, y, l.f.titulo, 13, PRINCIPAL, "LAS 24 PROVINCIAS");
        l.linea(MARGEN, y - 8, ANCHO - MARGEN, y - 8, PRINCIPAL, 0.8f);
        y = tabla(l, b, y - 36);
        y = l.parrafo(MARGEN, y - 4, UTIL, l.f.cursiva, 7, 9, GRIS, "Tabla 1. Casos notificados en la semana de los datos "
                + "y probabilidad de brote para la semana del pronóstico, por provincia. "
                + "Fuente: KADI, con casos de las Gacetas epidemiológicas del MSP.");

        y -= 16;
        l.texto(MARGEN, y, l.f.negrita, 10.5f, PRINCIPAL, "Notas metodológicas");
        y -= 14;
        for (String[] nota : notas(b)) {
            String titulo = nota[0] + ". ";
            l.texto(MARGEN, y, l.f.negrita, 7.8f, TEXTO, titulo);
            y = l.parrafoSangria(MARGEN, y, UTIL, Lienzo.ancho(l.f.negrita, 7.8f, titulo), l.f.normal, 7.8f, 10.2f,
                    TEXTO, nota[1]) - 3;
        }
        l.parrafo(MARGEN, y - 4, UTIL, l.f.cursiva, 7.8f, 10.2f, GRIS,
                "Este boletín apoya la vigilancia epidemiológica y no reemplaza la investigación de campo ni la "
                        + "confirmación de laboratorio. Las cifras de semanas recientes pueden cambiar cuando el MSP publique "
                        + "nuevas gacetas.");
    }

    private float tabla(Lienzo l, Boletin b, float y) throws IOException {
        Map<String, Map<String, RiesgoProvincia>> porEnfermedad = new LinkedHashMap<>();
        Map<String, String> nombres = new HashMap<>();
        for (Boletin.Seccion s : b.secciones()) {
            Map<String, RiesgoProvincia> m = new HashMap<>();
            s.provincias().forEach(p -> {
                m.put(p.codProvincia(), p);
                nombres.put(p.codProvincia(), p.provincia());
            });
            porEnfermedad.put(s.enfermedad(), m);
        }
        Collator orden = Collator.getInstance(Locale.forLanguageTag("es"));
        List<String> codigos = nombres.keySet().stream()
                .sorted(Comparator.comparing(nombres::get, orden)).toList();

        float inicioBloques = MARGEN + 140;
        float bloque = (ANCHO - MARGEN - inicioBloques) / Math.max(1, b.secciones().size());
        float fila = 13.2f;
        // encabezado de dos niveles: enfermedad y, debajo, casos, probabilidad y nivel
        int i = 0;
        for (Boletin.Seccion s : b.secciones()) {
            float bx = inicioBloques + i++ * bloque;
            l.texto(bx + 8, y + 15, l.f.negrita, 8.5f, PRINCIPAL, capital(TextoBoletin.nombre(s.enfermedad())));
            l.textoDerecha(bx + bloque - 2, y + 15, l.f.normal, 6.5f, GRIS,
                    "datos " + corto(s.inicio()) + " · pronóstico " + corto(s.inicioPronostico()));
            l.linea(bx + 8, y + 10, bx + bloque - 2, y + 10, PRINCIPAL, 0.6f);
        }
        l.rect(MARGEN - 4, y - 4, UTIL + 8, fila, GRIS_CLARO);
        l.texto(MARGEN, y, l.f.negrita, 7.5f, TEXTO, "Provincia");
        for (int k = 0; k < b.secciones().size(); k++) {
            float bx = inicioBloques + k * bloque;
            l.textoDerecha(bx + bloque * 0.32f, y, l.f.negrita, 7.5f, TEXTO, "Casos");
            l.textoDerecha(bx + bloque * 0.64f, y, l.f.negrita, 7.5f, TEXTO, "Probabilidad");
            l.textoCentrado(bx + bloque * 0.84f, y, l.f.negrita, 7.5f, TEXTO, "Nivel");
        }
        y -= fila;
        int n = 0;
        for (String codigo : codigos) {
            if (n++ % 2 == 1) {
                l.rect(MARGEN - 4, y - 4, UTIL + 8, fila, FONDO);
            }
            l.texto(MARGEN, y, l.f.normal, 7.8f, TEXTO, nombres.get(codigo));
            i = 0;
            for (Boletin.Seccion s : b.secciones()) {
                float bx = inicioBloques + i++ * bloque;
                RiesgoProvincia p = porEnfermedad.get(s.enfermedad()).get(codigo);
                if (p == null) {
                    l.textoCentrado(bx + bloque / 2, y, l.f.normal, 7.8f, GRIS, "sin dato");
                    continue;
                }
                l.textoDerecha(bx + bloque * 0.32f, y, l.f.normal, 7.8f, TEXTO,
                        p.casos() == null ? "–" : TextoBoletin.entero(p.casos()));
                l.textoDerecha(bx + bloque * 0.64f, y, l.f.negrita, 7.8f, TEXTO, TextoExplicacion.porcentaje(p.probabilidad()));
                Color c = NIVELES.getOrDefault(p.nivel(), SIN_DATO);
                float cx = bx + bloque * 0.84f;
                l.rect(cx - 19, y - 2.5f, 38, 10, c);
                l.textoCentrado(cx, y, l.f.negrita, 6.8f, "bajo".equals(p.nivel()) ? TEXTO : Color.WHITE, p.nivel());
            }
            y -= fila;
        }
        return y;
    }

    /** Aclara el horizonte más largo de la enfermedad que va atrasada, si alguna lo va. */
    static String desfase(Boletin b) {
        return b.secciones().stream().filter(s -> s.horizonte() != b.horizonte()).findFirst()
                .map(s -> " (" + s.horizonte() + " en " + TextoBoletin.nombre(s.enfermedad()) + ", que va "
                        + (s.horizonte() - b.horizonte() == 1 ? "una semana atrasada" : (s.horizonte() - b.horizonte()) + " semanas atrasada")
                        + ", para que las dos enfermedades pronostiquen la misma semana)")
                .orElse("");
    }

    private List<String[]> notas(Boletin b) {
        List<String[]> notas = new ArrayList<>();
        notas.add(new String[] {"Cómo se calcula el riesgo", "Para cada provincia y semana, el sistema estima la probabilidad "
                + "de que haya brote " + b.horizonte() + " semanas después" + desfase(b) + ", a partir de los casos recientes, la época del año, "
                + "la lluvia, la temperatura, la humedad, el agua estancada detectada por radar y la situación de las "
                + "provincias vecinas. El modelo se eligió con validación walk-forward (2022 a 2024) y se evaluó con 2025 y "
                + "2026, semanas que no usó para aprender a distinguir un brote."});
        notas.add(new String[] {"Brote", "Una provincia está en brote cuando sus casos de la semana superan el canal "
                + "endémico: el promedio más dos desviaciones estándar de los casos de esa época en la misma provincia, "
                + "de 2020 a 2024. Además, hacen falta al menos 2 casos en la semana."});
        List<String> metricas = new ArrayList<>();
        for (Boletin.Seccion s : b.secciones()) {
            Metrica m = s.desempeno();
            if (m == null) {
                continue;
            }
            metricas.add(capital(s.enfermedad()) + ": " + MODELOS.getOrDefault(m.modelo(), m.modelo().replace('_', ' '))
                    + ", AUC ROC " + decimal(m.aucRoc()) + ", AUC PR " + decimal(m.aucPr()) + ", sensibilidad "
                    + porcentaje(m.recall()) + ", precisión " + porcentaje(m.precision())
                    + (m.precisionAlto() == null ? "" : " (" + porcentaje(m.precisionAlto()) + " en riesgo alto)") + ", "
                    + "aviso en el " + porcentaje(m.tasaAlertas()) + " de las semanas");
        }
        notas.add(new String[] {"Niveles de riesgo", "Riesgo alto: es más probable que haya brote a que no "
                + "(probabilidad de 50 % o más); riesgo medio: entre 15 % y 50 %; riesgo bajo: menos de 15 %. El "
                + "riesgo medio empieza pronto para que se escapen pocos brotes, aunque haya más falsas alarmas. Las "
                + "probabilidades se ajustaron con 2025 y 2026 para que se parezcan a la frecuencia real de los brotes."});
        if (!metricas.isEmpty()) {
            notas.add(new String[] {"Desempeño en la prueba (2025 y 2026, avisos de riesgo medio o alto)", String.join(". ", metricas) + "."});
        }
        List<String> estimadas = new ArrayList<>();
        for (Boletin.Seccion s : b.secciones()) {
            estimadas.add(s.comparacion().semanasEstimadas() + " en " + s.enfermedad());
        }
        notas.add(new String[] {"Casos semanales y semanas estimadas", "Los casos de una semana son la diferencia entre "
                + "los acumulados de dos gacetas seguidas del MSP, así que una semana puede incluir notificaciones "
                + "atrasadas. Cuando falta la gaceta de una semana, su acumulado se interpola entre los publicados antes y "
                + "después; esa semana y la siguiente se marcan como estimadas (*). Semanas de " + b.anio() + " con alguna "
                + "provincia estimada: " + unir(estimadas) + "."});
        String modeloLenguaje = b.secciones().stream().filter(s -> Redaccion.OLLAMA.equals(s.fuenteResumen()))
                .map(Boletin.Seccion::modeloLenguaje).filter(Objects::nonNull).findFirst().orElse(null);
        notas.add(new String[] {"Análisis redactado", modeloLenguaje == null
                ? "Los análisis se arman con un texto fijo a partir de los datos."
                : "Los análisis los redacta " + modeloLenguaje + ", un modelo de lenguaje que corre en el servidor de KADI "
                        + "(Ollama). Cada cifra del texto se comprueba contra los datos; si alguna no coincide, se usa un "
                        + "texto fijo con los mismos datos."});
        notas.add(new String[] {"Fuentes", "Casos semanales: Gacetas epidemiológicas del Ministerio de Salud Pública (MSP). "
                + "Lluvia: CHIRPS (UCSB). Temperatura y humedad: Open-Meteo. Agua estancada: radar Sentinel-1 (Google "
                + "Earth Engine). Población: INEC. Procesamiento: Hadoop, Spark y Kafka; mapas con PostGIS."});
        return notas;
    }

    // ---------------------------------------------------------------- utilidades

    private static String numero(Boletin b) {
        return b.semana() + "-" + b.anio();
    }

    private static String corto(LocalDate d) {
        return d.getDayOfMonth() + " " + MESES_CORTOS[d.getMonthValue() - 1];
    }

    private static String signo(Double cambio) {
        if (cambio == null) {
            return "–";
        }
        long r = Math.round(cambio);
        return (r > 0 ? "+" : r < 0 ? "−" : "") + Math.abs(r) + " %";
    }

    private static String unir(List<String> partes) {
        if (partes.size() <= 1) {
            return partes.isEmpty() ? "" : partes.get(0);
        }
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    private static double valor(Double d) {
        return d == null ? 0 : d;
    }

    private static String decimal(Double d) {
        return d == null ? "–" : String.format(Locale.forLanguageTag("es-EC"), "%.2f", d);
    }

    private static String porcentaje(Double d) {
        return d == null ? "–" : TextoExplicacion.porcentaje(d);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static byte[] recurso(String ruta) {
        try (InputStream in = BoletinPdf.class.getResourceAsStream(ruta)) {
            if (in == null) {
                throw new IllegalStateException("Falta la fuente " + ruta);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PDFont fuente(PDDocument doc, byte[] ttf) throws IOException {
        return PDType0Font.load(doc, new ByteArrayInputStream(ttf), true);
    }

    private record Fuentes(PDFont normal, PDFont negrita, PDFont cursiva, PDFont titulo) {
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
        /** Solo mide: recorre el mismo diseño sin dibujar, para saber cuánto alto ocupa. */
        final boolean medir;

        Lienzo(PDPageContentStream cs, Fuentes f) {
            this(cs, f, false);
        }

        private Lienzo(PDPageContentStream cs, Fuentes f, boolean medir) {
            this.cs = cs;
            this.f = f;
            this.medir = medir;
        }

        Lienzo medidor() {
            return new Lienzo(cs, f, true);
        }

        void texto(float x, float y, PDFont fuente, float tam, Color color, String s) throws IOException {
            if (medir || s == null || s.isEmpty()) {
                return;
            }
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
            return parrafoSangria(x, y, ancho, 0, fuente, tam, interlinea, color, s);
        }

        /** Párrafo cuya primera línea empieza {@code sangria} puntos a la derecha (tras un título en línea). */
        float parrafoSangria(float x, float y, float ancho, float sangria, PDFont fuente, float tam, float interlinea,
                             Color color, String s) throws IOException {
            if (s == null || s.isBlank()) {
                return y;
            }
            float desplazamiento = sangria;
            for (String parte : s.split("\\R")) {
                StringBuilder linea = new StringBuilder();
                // el espacio fijo de los miles no corta la línea
                for (String palabra : parte.trim().split("[ \\t]+")) {
                    String prueba = linea.isEmpty() ? palabra : linea + " " + palabra;
                    if (ancho(fuente, tam, prueba) > ancho - desplazamiento && !linea.isEmpty()) {
                        texto(x + desplazamiento, y, fuente, tam, color, linea.toString());
                        y -= interlinea;
                        desplazamiento = 0;
                        linea = new StringBuilder(palabra);
                    } else {
                        linea = new StringBuilder(prueba);
                    }
                }
                if (!linea.isEmpty()) {
                    texto(x + desplazamiento, y, fuente, tam, color, linea.toString());
                    y -= interlinea;
                    desplazamiento = 0;
                }
            }
            return y;
        }

        void rect(float x, float y, float ancho, float alto, Color color) throws IOException {
            if (medir) {
                return;
            }
            cs.setNonStrokingColor(color);
            cs.addRect(x, y, ancho, alto);
            cs.fill();
        }

        /** Rayas diagonales blancas dentro de un rectángulo (semana estimada). */
        void rayas(float x, float y, float ancho, float alto) throws IOException {
            if (medir) {
                return;
            }
            cs.saveGraphicsState();
            cs.addRect(x, y, ancho, alto);
            cs.clip();
            cs.setStrokingColor(Color.WHITE);
            cs.setLineWidth(1.1f);
            for (float d = -alto; d < ancho; d += 3.6f) {
                cs.moveTo(x + d, y);
                cs.lineTo(x + d + alto, y + alto);
            }
            cs.stroke();
            cs.restoreGraphicsState();
        }

        void marco(float x, float y, float ancho, float alto, Color color) throws IOException {
            if (medir) {
                return;
            }
            cs.setStrokingColor(color);
            cs.setLineWidth(0.6f);
            cs.addRect(x, y, ancho, alto);
            cs.stroke();
        }

        void linea(float x1, float y1, float x2, float y2, Color color, float grosor) throws IOException {
            if (medir) {
                return;
            }
            cs.setStrokingColor(color);
            cs.setLineWidth(grosor);
            cs.moveTo(x1, y1);
            cs.lineTo(x2, y2);
            cs.stroke();
        }

        void circulo(float cx, float cy, float r, Color color) throws IOException {
            if (medir) {
                return;
            }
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

        /** Quita los caracteres que la fuente no tiene (por ejemplo, emojis). */
        static String seguro(PDFont fuente, String s) {
            StringBuilder sb = new StringBuilder(s.length());
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                String c = new String(Character.toChars(cp));
                i += Character.charCount(cp);
                if (cp == '\t') {
                    sb.append(' ');
                    continue;
                }
                try {
                    fuente.encode(c);
                    sb.append(c);
                } catch (IllegalArgumentException | IOException e) {
                    sb.append(cp == '≥' ? ">=" : cp == '≤' ? "<=" : cp == ESPACIO_FIJO ? " " : "");
                }
            }
            // un carácter quitado entre dos espacios no debe dejar un espacio doble
            return sb.toString().replaceAll(" {2,}", " ");
        }
    }
}
