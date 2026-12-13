package ec.kadi.api.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte una explicación en hechos legibles para el modelo de lenguaje, en un texto de
 * plantilla de respaldo, y comprueba que un texto generado no invente cifras.
 */
public final class TextoExplicacion {

    public static final String SISTEMA = """
            Eres KADI, el sistema de alerta temprana de dengue y leptospirosis del Ecuador. Explicas a \
            autoridades y equipos de salud de una provincia, que no son estadísticos, por qué su \
            provincia tiene el riesgo de brote que tiene. Escribes en español, claro y cercano, como \
            un colega que avisa con tiempo.
            Reglas:
            - Usa solo los hechos que te doy. No inventes cifras, fechas, causas ni lugares, y no expliques cómo \
            se transmite la enfermedad.
            - Toda cifra que escribas debe aparecer tal cual en los hechos y siempre en números (24, no veinticuatro).
            - Habla de fechas, nunca de números de semana epidemiológica.
            - Usa palabras simples: di "más casos de lo normal para esta época" y no "canal endémico"; \
            no uses palabras técnicas como umbral, probabilidad logística, modelo o variable.
            - Escribe en tercera persona, nombrando la provincia; nunca digas "nuestra provincia" ni "nosotros".
            - Tono sereno y práctico, sin alarmismo: no uses palabras como crítico, urgente o grave.
            - Escribe un solo párrafo de exactamente 3 partes, sin títulos, listas, emojis ni markdown:
              1. El pronóstico: la provincia, la enfermedad, el nivel de riesgo, la semana y el porcentaje de probabilidad.
              2. El texto que está después de "Razones:", copiado entero y exacto, palabra por palabra y con los mismos números.
              3. La acción preventiva, que empieza con "Se recomienda".
              No añadas nada más: ni otras causas, ni qué significa el nivel, ni comentarios sobre los casos.
            - Si mencionas el nivel, escríbelo igual que en los hechos: riesgo alto, riesgo medio o riesgo bajo.
            - No des diagnósticos ni recomendaciones médicas individuales.""";

    private static final Locale ES = Locale.forLanguageTag("es-EC");
    private static final Pattern NUMERO = Pattern.compile("\\d+(?:[.,]\\d+)?");

    private static final Map<String, String> PREVENCION = Map.of(
            "dengue", "reforzar la eliminación de criaderos de mosquitos y la vigilancia de casos febriles",
            "leptospirosis", "reforzar el control de roedores, el manejo de aguas estancadas y la vigilancia de casos febriles");

    private static final Map<String, String> ENFERMEDAD = Map.of("dengue", "dengue", "leptospirosis", "leptospirosis");

    private TextoExplicacion() {
    }

    /** Con riesgo bajo no hay que reforzar nada: basta con sostener lo de siempre. */
    private static final Map<String, String> PREVENCION_BAJO = Map.of(
            "dengue", "mantener la eliminación de criaderos de mosquitos y la vigilancia de rutina",
            "leptospirosis", "mantener el control de roedores, el manejo de basura y agua y la vigilancia de rutina");

    /** Acción preventiva general de la enfermedad. */
    public static String prevencion(String enfermedad) {
        return PREVENCION.getOrDefault(enfermedad, "reforzar la vigilancia");
    }

    /** Acción preventiva según el nivel de riesgo: reforzar en medio o alto, mantener en bajo. */
    public static String prevencion(String enfermedad, String nivel) {
        return "bajo".equals(nivel) ? PREVENCION_BAJO.getOrDefault(enfermedad, "mantener la vigilancia de rutina")
                : prevencion(enfermedad);
    }

    private static final Pattern NIVEL = Pattern.compile(
            "\\b(alto|medio|bajo)\\s+riesgo\\b|\\briesgo\\s+(?:es\\s+)?(alto|medio|bajo)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern DA_POR_HECHO = Pattern.compile(
            "(?<!no )\\bse esperan?\\s+(?:que\\s+)?(?:un\\s+(?:posible\\s+)?brote|haya|más\\s+casos)", Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> PRONOSTICO = Map.of(
            "alto", "es más probable que haya un brote a que no",
            "medio", "un brote es posible, aunque no es lo más probable",
            "bajo", "es poco probable que haya un brote");

    /**
     * Falso si el texto le pone a la provincia un nivel de riesgo distinto del que tiene, o si da
     * por hecho el brote cuando el riesgo no es alto.
     */
    public static boolean nivelCorrecto(String texto, String nivel) {
        return ("alto".equals(nivel) || !DA_POR_HECHO.matcher(texto).find()) && NIVEL.matcher(texto).results()
                .allMatch(m -> nivel.equalsIgnoreCase(m.group(1) != null ? m.group(1) : m.group(2)));
    }

    /**
     * Las razones del riesgo en una o dos frases completas. Con riesgo bajo interesa sobre todo qué
     * lo mantiene bajo; con medio o alto, qué lo sube.
     */
    static String razones(Explicacion e) {
        if ("bajo".equals(e.nivel())) {
            List<String> bajan = Razones.bajan(e, 2);
            List<String> suben = Razones.suben(e, 1);
            if (bajan.isEmpty()) {
                return suben.isEmpty() ? "" : "Aunque " + suben.get(0) + ", el riesgo sigue siendo bajo.";
            }
            return "El riesgo es bajo porque " + unir(bajan) + "."
                    + (suben.isEmpty() ? "" : " Por otro lado, " + suben.get(0) + ".");
        }
        List<String> suben = Razones.suben(e, 3);
        List<String> bajan = Razones.bajan(e, 1);
        String frase = suben.isEmpty() ? "" : "El riesgo es " + e.nivel() + " porque " + unir(suben) + ".";
        return (frase + (bajan.isEmpty() ? "" : " Por otro lado, " + bajan.get(0) + ".")).strip();
    }

    /** Palabras que el modelo de lenguaje suele inventar; solo valen si también están en los hechos. */
    private static final List<String> SOSPECHOSAS = List.of("virus", "bacteri", "epidemi", "pandemi", "vecin", "cercan",
            "lluvi", "clima", "humedad", "temperatur", "densidad", "habitantes", "ultimo caso", "promedio", "veces", "doble",
            "triple", "duplic", "circulaci", "contagi", "transmi", "mosquit", "roedor", "inunda", "hospital", "muert",
            "fallec", "critic", "urgen", "grave", "nuestr", "esta semana", "semana pasada", "proxima semana", "actualmente",
            "favorable", "modelo", "variable", "factor");

    /** Fuera de la frase de las razones, el modelo de lenguaje no debe dar ni negar causas. */
    private static final List<String> CAUSAS = List.of("caso", "en curso", "hace ", "no hay", "no hubo", "aument", " sube",
            "disminu", "reduc", "porque", "debido", "se debe a", "gracias a", "ultimo brote");

    /**
     * Verdadero si el texto dice el nivel, el porcentaje y la semana correctos, copia las razones sin
     * cambiarlas y no menciona temas que no están en los hechos (por ejemplo, un virus en la leptospirosis).
     */
    public static boolean fiel(String texto, Explicacion e) {
        String plano = sinTildes(texto);
        String hechos = sinTildes(hechos(e));
        // la puntuación puede cambiar ("; " por ", "); las palabras no
        String razones = sinPuntuacion(sinTildes(razones(e)));
        String seguido = sinPuntuacion(plano);
        String resto = seguido.replace(razones, "").replace("mas casos de lo normal", "").replace("casos febriles", "");
        return seguido.contains(razones) && CAUSAS.stream().noneMatch(resto::contains) && nivelCorrecto(texto, e.nivel())
                && plano.replace(" %", "%").contains(porcentaje(e.probabilidad()).replace(" %", "%"))
                && plano.contains(sinTildes(rango(inicioPronostico(e))).replaceAll(" de \\d{4}$", ""))
                && SOSPECHOSAS.stream().noneMatch(p -> plano.contains(p) && !hechos.contains(p));
    }

    private static String sinPuntuacion(String texto) {
        return texto.replaceAll("[.,;:]", " ").replaceAll("\\s+", " ").strip();
    }

    private static String sinTildes(String texto) {
        return java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[\\x{A0}\\x{202F}]", " ").toLowerCase(Locale.ROOT);
    }

    /** Hechos que recibe el modelo de lenguaje. */
    public static String hechos(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append("Provincia: ").append(e.provincia()).append('\n');
        sb.append("Enfermedad: ").append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append('\n');
        sb.append("Última semana reportada: ").append(rango(Semana.inicioDe(e.anio(), e.semana()))).append('\n');
        sb.append("Pronóstico para la semana ").append(rango(inicioPronostico(e))).append(" (dentro de ")
                .append(e.horizonte()).append(" semanas)\n");
        sb.append("Nivel de riesgo: ").append(e.nivel()).append('\n');
        sb.append("Qué significa: ").append(PRONOSTICO.getOrDefault(e.nivel(), "")).append('\n');
        sb.append("Probabilidad de que haya brote en esa semana: ").append(porcentaje(e.probabilidad())).append('\n');
        sb.append("Brote: más casos de lo normal para esa época del año en la provincia\n");
        String razones = razones(e);
        if (!razones.isEmpty()) {
            sb.append("Razones: ").append(razones).append('\n');
        }
        sb.append("Acción preventiva: ").append(prevencion(e.enfermedad(), e.nivel()));
        return sb.toString();
    }

    /** Texto fijo, sin modelo de lenguaje, con los mismos hechos. */
    public static String plantilla(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.provincia()).append(" tiene riesgo ").append(e.nivel()).append(" de un brote de ")
                .append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append(" para la semana ")
                .append(rango(inicioPronostico(e))).append(": la probabilidad es de ")
                .append(porcentaje(e.probabilidad())).append('.');
        String razones = razones(e);
        if (!razones.isEmpty()) {
            sb.append(' ').append(razones);
        }
        sb.append(" Se recomienda ").append(prevencion(e.enfermedad(), e.nivel())).append('.');
        return sb.toString();
    }

    /** "a", "a y b", "a; b, y c". */
    private static String unir(List<String> frases) {
        if (frases.size() == 1) {
            return frases.get(0);
        }
        String inicio = String.join("; ", frases.subList(0, frases.size() - 1));
        return inicio + (inicio.contains(",") || frases.size() > 2 ? ", y " : " y ") + frases.get(frases.size() - 1);
    }

    /**
     * Verdadero si cada cifra del texto aparece en los hechos (o es su redondeo a entero). Las
     * cifras escritas con letras ("dieciséis", "setenta por ciento") también se comprueban.
     */
    public static boolean soloCifrasDe(String texto, String hechos) {
        texto = sinMiles(enNumeros(texto));
        hechos = sinMiles(hechos);
        Set<String> permitidas = new HashSet<>();
        Matcher m = NUMERO.matcher(hechos);
        while (m.find()) {
            BigDecimal n = numero(m.group());
            permitidas.add(normal(n));
            permitidas.add(normal(n.setScale(0, java.math.RoundingMode.HALF_UP)));
        }
        Matcher t = NUMERO.matcher(texto);
        while (t.find()) {
            if (!permitidas.contains(normal(numero(t.group())))) {
                return false;
            }
        }
        return true;
    }

    /** Números del 2 al 100 escritos con letras ("un", "uno" y "una" se dejan: casi nunca son cifras). */
    private static final Map<String, Integer> PALABRAS = Map.ofEntries(
            Map.entry("dos", 2), Map.entry("tres", 3), Map.entry("cuatro", 4), Map.entry("cinco", 5),
            Map.entry("seis", 6), Map.entry("siete", 7), Map.entry("ocho", 8), Map.entry("nueve", 9),
            Map.entry("diez", 10), Map.entry("once", 11), Map.entry("doce", 12), Map.entry("trece", 13),
            Map.entry("catorce", 14), Map.entry("quince", 15), Map.entry("dieciseis", 16), Map.entry("diecisiete", 17),
            Map.entry("dieciocho", 18), Map.entry("diecinueve", 19), Map.entry("veinte", 20), Map.entry("veintiuno", 21),
            Map.entry("veintidos", 22), Map.entry("veintitres", 23), Map.entry("veinticuatro", 24),
            Map.entry("veinticinco", 25), Map.entry("veintiseis", 26), Map.entry("veintisiete", 27),
            Map.entry("veintiocho", 28), Map.entry("veintinueve", 29), Map.entry("treinta", 30), Map.entry("cuarenta", 40),
            Map.entry("cincuenta", 50), Map.entry("sesenta", 60), Map.entry("setenta", 70), Map.entry("ochenta", 80),
            Map.entry("noventa", 90), Map.entry("cien", 100));
    /** Miles separados con punto o espacio ("54.385", "54 385"). */
    private static final Pattern MILES = Pattern.compile("(?<![\\d.,])\\d{1,3}(?:[. \\x{A0}\\x{202F}]\\d{3})+(?![\\d])");

    private static String sinMiles(String texto) {
        return MILES.matcher(texto).replaceAll(m -> m.group().replaceAll("\\D", ""));
    }

    private static final Pattern PALABRA = Pattern.compile("\\p{L}+");

    /** Cambia las cifras escritas con letras por números, para poder verificarlas. */
    static String enNumeros(String texto) {
        String sinTildes = java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        Matcher m = PALABRA.matcher(sinTildes);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Integer n = PALABRAS.get(m.group());
            m.appendReplacement(sb, n == null ? m.group() : String.valueOf(n));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Quita razonamientos {@code <think>} y espacios sobrantes de la respuesta del modelo. */
    public static String limpiar(String texto) {
        return texto == null ? "" : texto.replaceAll("(?s)<think>.*?</think>", "").replace("**", "").replace("Razones: ", "").strip();
    }

    /** Las {@code n} razones que más suben el riesgo, en una frase: "hubo 12 casos… y ya hay un brote en curso". */
    public static String motivos(Explicacion e, int n) {
        List<String> frases = Razones.suben(e, n);
        return frases.isEmpty() ? "" : unir(frases);
    }

    private static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre"};

    /** Domingo en que empieza la semana del pronóstico. */
    public static LocalDate inicioPronostico(Explicacion e) {
        return Semana.inicioDe(e.anio(), e.semana()).plusWeeks(e.horizonte());
    }

    /** "28 de noviembre de 2026". */
    public static String fecha(LocalDate d) {
        return diaYMes(d) + " de " + d.getYear();
    }

    public static String diaYMes(LocalDate d) {
        return d.getDayOfMonth() + " de " + MESES[d.getMonthValue() - 1];
    }

    /** Semana de domingo a sábado: "del 13 al 19 de diciembre de 2026" o "del 27 de diciembre al 2 de enero de 2027". */
    public static String rango(LocalDate inicio) {
        LocalDate fin = inicio.plusDays(6);
        if (inicio.getMonth() == fin.getMonth()) {
            return "del " + inicio.getDayOfMonth() + " al " + fecha(fin);
        }
        String desde = inicio.getDayOfMonth() + " de " + MESES[inicio.getMonthValue() - 1]
                + (inicio.getYear() == fin.getYear() ? "" : " de " + inicio.getYear());
        return "del " + desde + " al " + fecha(fin);
    }

    public static String porcentaje(double p) {
        return cifra(p * 100) + " %";
    }

    public static String cifra(double x) {
        return Math.abs(x - Math.rint(x)) < 0.05 || Math.abs(x) >= 100
                ? String.format(ES, "%.0f", x)
                : String.format(ES, "%.1f", x);
    }

    private static BigDecimal numero(String s) {
        return new BigDecimal(s.replace(',', '.'));
    }

    private static String normal(BigDecimal n) {
        return n.stripTrailingZeros().toPlainString();
    }
}
