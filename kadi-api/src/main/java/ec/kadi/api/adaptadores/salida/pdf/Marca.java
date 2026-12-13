package ec.kadi.api.adaptadores.salida.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBoolean;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.function.PDFunctionType3;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import org.apache.pdfbox.pdmodel.graphics.shading.PDShading;
import org.apache.pdfbox.pdmodel.graphics.shading.PDShadingType2;

/**
 * Logotipo e isotipo de KADI en vectores, con los trazos de {@code docs/brand/kadi-logo-*.svg}.
 * Los arcos de la D se pasaron a curvas de Bézier (cuartos de círculo de radio 50 y 34).
 */
final class Marca {

    private static final Pattern COMANDO = Pattern.compile("([MHVLCZ])([^MHVLCZ]*)");
    private static final Pattern NUMERO = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    /** Logotipo completo: el isotipo y, a su derecha, la palabra KADI. */
    static final Marca LOGO = new Marca(
            "M0,16.25 C27.5,11.25 50,6.25 75,6.25 C102.5,6.25 127.5,5 150,2.5 C130,10 105,22.5 75,22.5 C50,22.5 25,20 0,18.75 Z",
            "M75,25 C60,45 32.5,72.5 2.5,97.5 H26.25 C45,77.5 65,52.5 75,25 Z",
            "M75,25 C85,52.5 105,77.5 123.75,97.5 H147.5 C117.5,72.5 90,45 75,25 Z",
            "M184,0 H200 V100 H184 Z",
            "M210,50 L260,0 H283 L233,50 L283,100 H260 Z",
            "M306,100 L349,0 H371 L414,100 H396 L360,17 L324,100 Z",
            "M438,0 H454 V100 H438 Z",
            "M464,0 H488 C515.61,0 538,22.39 538,50 C538,77.61 515.61,100 488,100 H464 V84 H488 "
                    + "C506.78,84 522,68.78 522,50 C522,31.22 506.78,16 488,16 H464 Z",
            "M566,0 H582 V100 H566 Z");

    /** Solo la palabra KADI, para donde la K ya aparece cerca. */
    static final Marca LETRAS = new Marca(LOGO.trazos.subList(3, LOGO.trazos.size()).toArray(String[]::new));

    /** Isotipo: la K tumbada. */
    static final Marca ISOTIPO = new Marca(
            "M0,13 C22,9 40,5 60,5 C82,5 102,4 120,2 C104,8 84,18 60,18 C40,18 20,16 0,15 Z",
            "M60,20 C48,36 26,58 2,78 H21 C36,62 52,42 60,20 Z",
            "M60,20 C68,42 84,62 99,78 H118 C94,58 72,36 60,20 Z");

    private final List<String> trazos;
    private final double xMin;
    private final double xMax;
    private final double yMin;
    private final double yMax;

    private Marca(String... trazos) {
        this.trazos = List.of(trazos);
        double[] caja = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
        for (String d : trazos) {
            recorrer(d, (x, y) -> {
                caja[0] = Math.min(caja[0], x);
                caja[1] = Math.max(caja[1], x);
                caja[2] = Math.min(caja[2], y);
                caja[3] = Math.max(caja[3], y);
            }, null);
        }
        xMin = caja[0];
        xMax = caja[1];
        yMin = caja[2];
        yMax = caja[3];
    }

    /** Ancho que ocupa la marca dibujada con esa altura. */
    float ancho(float alto) {
        return (float) ((xMax - xMin) * alto / (yMax - yMin));
    }

    /** Dibuja la marca con su esquina inferior izquierda en (x, y) y la altura indicada. */
    void dibujar(PDPageContentStream cs, float x, float y, float alto, Color color) throws IOException {
        cs.setNonStrokingColor(color);
        for (String d : trazos) {
            trazar(cs, d, x, y, alto / (yMax - yMin));
            cs.fillEvenOdd();
        }
    }

    /**
     * Igual que {@link #dibujar}, con el brillo metálico de la web: blanco arriba a la izquierda y gris abajo a la
     * derecha (el mismo degradado de {@code IsotipoMetal} en kadi-web).
     */
    void dibujarMetal(PDPageContentStream cs, float x, float y, float alto) throws IOException {
        double escala = alto / (yMax - yMin);
        cs.saveGraphicsState();
        for (String d : trazos) {
            trazar(cs, d, x, y, escala);
        }
        cs.clip();
        cs.shadingFill(metal((float) (x - xMin * escala), (float) (y + yMax * escala),
                (float) (x + (120 - xMin) * escala), (float) (y + (yMax - 80) * escala)));
        cs.restoreGraphicsState();
    }

    private static PDShading metal(float x0, float y0, float x1, float y1) {
        COSArray tramos = new COSArray();
        tramos.add(tramo(1f, 0xDA / 255f));
        tramos.add(tramo(0xDA / 255f, 0x6E / 255f));
        COSDictionary f = new COSDictionary();
        f.setInt(COSName.FUNCTION_TYPE, 3);
        f.setItem(COSName.DOMAIN, numeros(0, 1));
        f.setItem(COSName.FUNCTIONS, tramos);
        f.setItem(COSName.BOUNDS, numeros(0.5f));
        f.setItem(COSName.ENCODE, numeros(0, 1, 0, 1));

        PDShadingType2 s = new PDShadingType2(new COSDictionary());
        s.setShadingType(PDShading.SHADING_TYPE2);
        s.setColorSpace(PDDeviceRGB.INSTANCE);
        s.setCoords(numeros(x0, y0, x1, y1));
        s.setFunction(new PDFunctionType3(f));
        COSArray extender = new COSArray();
        extender.add(COSBoolean.TRUE);
        extender.add(COSBoolean.TRUE);
        s.setExtend(extender);
        return s;
    }

    /** Paso lineal de un gris a otro. */
    private static COSDictionary tramo(float desde, float hasta) {
        COSDictionary f = new COSDictionary();
        f.setInt(COSName.FUNCTION_TYPE, 2);
        f.setItem(COSName.DOMAIN, numeros(0, 1));
        f.setItem(COSName.C0, numeros(desde, desde, desde));
        f.setItem(COSName.C1, numeros(hasta, hasta, hasta));
        f.setItem(COSName.N, COSInteger.ONE);
        return f;
    }

    private static COSArray numeros(float... valores) {
        COSArray a = new COSArray();
        for (float v : valores) {
            a.add(new COSFloat(v));
        }
        return a;
    }

    /** Agrega un trazo al camino actual, sin pintarlo. */
    private void trazar(PDPageContentStream cs, String d, float x, float y, double escala) throws IOException {
        List<IOException> errores = new ArrayList<>();
        recorrer(d, null, (comando, puntos) -> {
            try {
                float[] p = new float[puntos.length];
                for (int i = 0; i < puntos.length; i += 2) {
                    p[i] = (float) (x + (puntos[i] - xMin) * escala);
                    // en SVG el eje y crece hacia abajo
                    p[i + 1] = (float) (y + (yMax - puntos[i + 1]) * escala);
                }
                switch (comando) {
                    case 'M' -> cs.moveTo(p[0], p[1]);
                    case 'L' -> cs.lineTo(p[0], p[1]);
                    case 'C' -> cs.curveTo(p[0], p[1], p[2], p[3], p[4], p[5]);
                    default -> cs.closePath();
                }
            } catch (IOException e) {
                errores.add(e);
            }
        });
        if (!errores.isEmpty()) {
            throw errores.get(0);
        }
    }

    private interface Punto {
        void en(double x, double y);
    }

    private interface Segmento {
        void con(char comando, double[] puntos);
    }

    /** Recorre un atributo d de SVG con comandos absolutos M, H, V, L, C y Z. */
    private static void recorrer(String d, Punto punto, Segmento segmento) {
        double x = 0;
        double y = 0;
        Matcher m = COMANDO.matcher(d);
        while (m.find()) {
            char c = m.group(1).charAt(0);
            List<Double> n = new ArrayList<>();
            Matcher numeros = NUMERO.matcher(m.group(2));
            while (numeros.find()) {
                n.add(Double.parseDouble(numeros.group()));
            }
            switch (c) {
                case 'M', 'L' -> {
                    x = n.get(0);
                    y = n.get(1);
                    emitir(punto, segmento, c, x, y);
                }
                case 'H' -> {
                    x = n.get(0);
                    emitir(punto, segmento, 'L', x, y);
                }
                case 'V' -> {
                    y = n.get(0);
                    emitir(punto, segmento, 'L', x, y);
                }
                case 'C' -> {
                    double[] p = {n.get(0), n.get(1), n.get(2), n.get(3), n.get(4), n.get(5)};
                    x = p[4];
                    y = p[5];
                    if (punto != null) {
                        for (int i = 0; i < 6; i += 2) {
                            punto.en(p[i], p[i + 1]);
                        }
                    }
                    if (segmento != null) {
                        segmento.con('C', p);
                    }
                }
                default -> {
                    if (segmento != null) {
                        segmento.con('Z', new double[0]);
                    }
                }
            }
        }
    }

    private static void emitir(Punto punto, Segmento segmento, char c, double x, double y) {
        if (punto != null) {
            punto.en(x, y);
        }
        if (segmento != null) {
            segmento.con(c, new double[] {x, y});
        }
    }
}
