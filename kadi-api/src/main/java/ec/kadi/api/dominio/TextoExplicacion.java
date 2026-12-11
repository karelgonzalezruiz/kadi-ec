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
            - Usa solo los hechos que te doy. No inventes cifras, fechas, causas ni lugares.
            - Respeta si cada factor SUBE o BAJA el riesgo; nunca digas lo contrario.
            - Cada factor habla de lo que dice su nombre: si dice casos, son casos de personas (no mosquitos \
            ni otra cosa); si dice lluvia, es lluvia.
            - Toda cifra que escribas debe aparecer tal cual en los hechos y siempre en números (24, no veinticuatro).
            - Habla de fechas, nunca de números de semana epidemiológica.
            - Usa palabras simples: di "más casos de lo normal para esta época" y no "canal endémico"; \
            no uses palabras técnicas como umbral, probabilidad logística, modelo o variable.
            - Escribe en tercera persona, nombrando la provincia; nunca digas "nuestra provincia" ni "nosotros".
            - Tono sereno y práctico, sin alarmismo: no uses palabras como crítico, urgente o grave.
            - Un brote significa que la provincia tendrá más casos de lo normal para esa época del año; \
            no es el riesgo de que una persona se contagie.
            - Escribe un solo párrafo de 3 o 4 frases cortas, sin títulos, listas, emojis ni markdown.
            - Si mencionas el nivel, escríbelo igual que en los hechos: riesgo alto, riesgo medio o riesgo bajo.
            - Empieza con el pronóstico tal como está en los hechos, con sus fechas y el porcentaje de probabilidad. \
            Si el riesgo es medio o bajo, no digas que se espera un brote; \
            luego explica las razones principales; si hay algo que lo modera, dilo en una frase.
            - Cierra con la acción preventiva indicada en los hechos.
            - No des diagnósticos ni recomendaciones médicas individuales.""";

    private static final Locale ES = Locale.forLanguageTag("es-EC");
    private static final Pattern NUMERO = Pattern.compile("\\d+(?:[.,]\\d+)?");

    private static final Map<String, String> UNIDADES = Map.ofEntries(
            Map.entry("lluvia", " mm"), Map.entry("agua", " % del área"), Map.entry("temp", " °C"),
            Map.entry("humedad", " %"), Map.entry("densidad", " hab/km²"), Map.entry("tasa", " por 100 000 hab."),
            Map.entry("vecinos", " por 100 000 hab."));

    private static final Map<String, String> PREVENCION = Map.of(
            "dengue", "reforzar la eliminación de criaderos de mosquitos y la vigilancia de casos febriles",
            "leptospirosis", "reforzar el control de roedores, el manejo de aguas estancadas y la vigilancia de casos febriles");

    private static final Map<String, String> ENFERMEDAD = Map.of("dengue", "dengue", "leptospirosis", "leptospirosis");

    private TextoExplicacion() {
    }

    /** Acción preventiva general de la enfermedad. */
    public static String prevencion(String enfermedad) {
        return PREVENCION.getOrDefault(enfermedad, "reforzar la vigilancia");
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

    /** Hechos que recibe el modelo de lenguaje. */
    public static String hechos(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append("Provincia: ").append(e.provincia()).append('\n');
        sb.append("Enfermedad: ").append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append('\n');
        sb.append("Datos hasta el ").append(fecha(finDatos(e))).append('\n');
        sb.append("Pronóstico para la semana ").append(rango(inicioPronostico(e))).append(" (dentro de ")
                .append(e.horizonte()).append(" semanas)\n");
        sb.append("Nivel de riesgo: ").append(e.nivel()).append('\n');
        sb.append("Qué significa: ").append(PRONOSTICO.getOrDefault(e.nivel(), "")).append('\n');
        sb.append("Probabilidad de que haya brote en esa semana: ").append(porcentaje(e.probabilidad())).append('\n');
        sb.append("Brote: más casos de lo normal para esa época del año en la provincia\n");
        List<ModeloLineal.Aporte> aFavor = e.aportes().stream().filter(a -> a.aporte() > 0).limit(3).toList();
        List<ModeloLineal.Aporte> enContra = e.aportes().stream().filter(a -> a.aporte() < 0).limit(1).toList();
        if (!aFavor.isEmpty()) {
            sb.append("Factores que más suben el riesgo:\n");
            aFavor.forEach(a -> sb.append("- SUBE el riesgo: ").append(factor(a)).append('\n'));
        }
        if (!enContra.isEmpty()) {
            sb.append("Factor que más lo baja:\n");
            enContra.forEach(a -> sb.append("- BAJA el riesgo: ").append(factor(a)).append('\n'));
        }
        sb.append("Acción preventiva: ").append(PREVENCION.getOrDefault(e.enfermedad(), "reforzar la vigilancia"));
        return sb.toString();
    }

    /** Texto fijo, sin modelo de lenguaje, con los mismos hechos. */
    public static String plantilla(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.provincia()).append(" tiene riesgo ").append(e.nivel()).append(" de un brote de ")
                .append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append(" para la semana ")
                .append(rango(inicioPronostico(e))).append(": la probabilidad es de ")
                .append(porcentaje(e.probabilidad())).append(", con datos hasta el ").append(fecha(finDatos(e)))
                .append('.');
        List<ModeloLineal.Aporte> aFavor = e.aportes().stream().filter(a -> a.aporte() > 0).limit(3).toList();
        if (!aFavor.isEmpty()) {
            sb.append(" Lo que más pesa: ");
            for (int i = 0; i < aFavor.size(); i++) {
                sb.append(i == 0 ? "" : i == aFavor.size() - 1 ? " y " : "; ").append(factor(aFavor.get(i)));
            }
            sb.append('.');
        }
        e.aportes().stream().filter(a -> a.aporte() < 0).findFirst()
                .ifPresent(a -> sb.append(" Lo modera: ").append(factor(a)).append('.'));
        sb.append(" Se recomienda ").append(PREVENCION.getOrDefault(e.enfermedad(), "reforzar la vigilancia")).append('.');
        return sb.toString();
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
        return texto == null ? "" : texto.replaceAll("(?s)<think>.*?</think>", "").replace("**", "").strip();
    }

    static String factor(ModeloLineal.Aporte a) {
        String nombre = a.descripcion().replace(" (escala logarítmica)", "");
        String variable = a.variable();
        if (a.valor() == null || variable.endsWith("_semana")) {
            return nombre;
        }
        if (variable.startsWith("brote")) {
            return nombre + ": " + (a.valor() >= 0.5 ? "sí" : "no");
        }
        if (variable.startsWith("razon")) {
            return nombre + ": " + cifra(a.valor()) + " veces lo normal (en promedio, " + cifra(a.promedio()) + " veces)";
        }
        if (variable.startsWith("tendencia")) {
            return nombre + ": " + cifra(Math.expm1(a.valor()) * 100) + " %";
        }
        double valor = a.valor();
        double promedio = a.promedio();
        if (variable.startsWith("log_")) {
            valor = Math.expm1(valor);
            promedio = Math.expm1(promedio);
        }
        String unidad = unidad(variable);
        return nombre + ": " + cifra(valor) + unidad + " (habitual " + cifra(promedio) + unidad + ")";
    }

    private static String unidad(String variable) {
        if (variable.startsWith("razon") || variable.startsWith("casos") || variable.startsWith("log_")
                || variable.startsWith("semanas")) {
            return "";
        }
        return UNIDADES.entrySet().stream().filter(u -> variable.startsWith(u.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse("");
    }

    /**
     * Las {@code n} razones que más suben el riesgo, en una frase simple para cualquier lector:
     * "los casos de esta semana son 3,3 veces lo normal para la época y ya hay un brote en curso".
     */
    public static String motivos(Explicacion e, int n) {
        List<String> frases = e.aportes().stream().filter(a -> a.aporte() > 0).map(TextoExplicacion::motivo)
                .filter(m -> !m.isEmpty()).distinct().limit(n).toList();
        if (frases.size() <= 1) {
            return frases.isEmpty() ? "" : frases.get(0);
        }
        return String.join(", ", frases.subList(0, frases.size() - 1)) + " y " + frases.get(frases.size() - 1);
    }

    static String motivo(ModeloLineal.Aporte a) {
        String v = a.variable();
        Double valor = a.valor();
        if (v.endsWith("_semana")) {
            return "es la época del año en que suelen subir los casos";
        }
        if (valor == null) {
            return a.descripcion();
        }
        if (v.equals("brote")) {
            return valor >= 0.5 ? "ya hay un brote en curso" : "";
        }
        if (v.equals("brote_lag1")) {
            return valor >= 0.5 ? "hubo brote la semana anterior" : "";
        }
        if (v.equals("semanas_desde_brote")) {
            long semanas = Math.round(valor);
            return "el último brote fue hace " + semanas + (semanas == 1 ? " semana" : " semanas");
        }
        if (v.equals("razon_umbral")) {
            return "los casos de esta semana son " + cifra(valor) + " veces lo normal para la época";
        }
        if (v.equals("razon_umbral_lag1")) {
            return "los casos de la semana anterior fueron " + cifra(valor) + " veces lo normal para la época";
        }
        if (v.startsWith("tendencia")) {
            return "los casos subieron un " + cifra(Math.expm1(valor) * 100) + " %";
        }
        double x = v.startsWith("log_") ? Math.expm1(valor) : valor;
        double habitual = v.startsWith("log_") ? Math.expm1(a.promedio()) : a.promedio();
        if (v.startsWith("vecinos")) {
            return "hay muchos casos en las provincias vecinas";
        }
        if (v.startsWith("densidad")) {
            return "es una provincia muy poblada";
        }
        String unidad = unidad(v);
        String nombre = a.descripcion().replace(" (escala logarítmica)", "");
        return nombre + ": " + cifra(x) + unidad + (x >= habitual ? ", más" : ", menos") + " de lo habitual (" + cifra(habitual) + unidad + ")";
    }

    private static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre"};

    /** Sábado en que terminan los datos de la explicación. */
    public static LocalDate finDatos(Explicacion e) {
        return Semana.inicioDe(e.anio(), e.semana()).plusDays(6);
    }

    /** Domingo en que empieza la semana del pronóstico. */
    public static LocalDate inicioPronostico(Explicacion e) {
        return Semana.inicioDe(e.anio(), e.semana()).plusWeeks(e.horizonte());
    }

    /** "28 de noviembre de 2026". */
    public static String fecha(LocalDate d) {
        return d.getDayOfMonth() + " de " + MESES[d.getMonthValue() - 1] + " de " + d.getYear();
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
