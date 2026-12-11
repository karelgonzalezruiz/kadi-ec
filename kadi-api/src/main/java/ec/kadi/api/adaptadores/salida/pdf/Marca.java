package ec.kadi.api.adaptadores.salida.pdf;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/**
 * Logotipo e isotipo de KADI en vectores, con los trazos de {@code docs/brand/kadi-logo-*.svg}.
 * Los arcos de la D se pasaron a curvas de Bézier (cuarto de círculo de radio 30).
 */
final class Marca {

    private static final Pattern COMANDO = Pattern.compile("([MHVLCZ])([^MHVLCZ]*)");
    private static final Pattern NUMERO = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    /** Logotipo completo: K con estela, A, D e I. */
    static final Marca LOGO = new Marca(
            "M0,0 H30 V100 H0 Z",
            "M36,30 C126,-14 300,-58 650,-50 C320,-46 146,4 70,50 L146,100 L110,100 L36,51.3 Z",
            "M243,0 L273,0 L330,100 L292,100 L258,40.4 L224,100 L186,100 Z",
            "M370,0 H480 C496.57,0 510,13.43 510,30 V70 C510,86.57 496.57,100 480,100 H370 Z M400,17 V83 H480 V17 Z",
            "M550,0 H580 V100 H550 Z");

    /** Isotipo: la K con su estela. */
    static final Marca ISOTIPO = new Marca(
            "M0,0 H30 V100 H0 Z",
            "M36,30 C96,-6 150,-36 232,-36 C160,-28 112,22 70,50 L146,100 L110,100 L36,51.3 Z");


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
        double escala = alto / (yMax - yMin);
        cs.setNonStrokingColor(color);
        for (String d : trazos) {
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
            cs.fillEvenOdd();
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
