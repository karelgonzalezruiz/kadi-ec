package ec.kadi.api.dominio;

import java.math.BigDecimal;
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
            Eres analista del sistema de alerta temprana KADI del Ecuador. Escribes en español, para \
            técnicos de salud pública, por qué una provincia tiene el riesgo de brote que tiene.
            Reglas:
            - Usa solo los hechos que te doy. No inventes cifras, fechas, causas ni lugares.
            - Toda cifra que escribas debe aparecer tal cual en los hechos.
            - Escribe un solo párrafo de 3 o 4 frases, sin títulos, listas ni markdown.
            - Empieza por el nivel de riesgo y la probabilidad; luego los factores que más lo suben; \
            menciona un factor que lo baja si lo hay.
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

    /** Hechos numerados que recibe el modelo de lenguaje. */
    public static String hechos(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append("Provincia: ").append(e.provincia()).append('\n');
        sb.append("Enfermedad: ").append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append('\n');
        sb.append("Semana epidemiológica: ").append(e.semana()).append(" de ").append(e.anio()).append('\n');
        sb.append("Pronóstico a ").append(e.horizonte()).append(" semanas\n");
        sb.append("Nivel de riesgo: ").append(e.nivel()).append('\n');
        sb.append("Probabilidad de brote: ").append(porcentaje(e.probabilidad())).append('\n');
        sb.append("Umbral de alerta: ").append(porcentaje(e.umbral())).append('\n');
        List<ModeloLineal.Aporte> aFavor = e.aportes().stream().filter(a -> a.aporte() > 0).limit(3).toList();
        List<ModeloLineal.Aporte> enContra = e.aportes().stream().filter(a -> a.aporte() < 0).limit(1).toList();
        if (!aFavor.isEmpty()) {
            sb.append("Factores que más suben el riesgo:\n");
            aFavor.forEach(a -> sb.append("- ").append(factor(a)).append('\n'));
        }
        if (!enContra.isEmpty()) {
            sb.append("Factor que más lo baja:\n");
            enContra.forEach(a -> sb.append("- ").append(factor(a)).append('\n'));
        }
        sb.append("Acción preventiva: ").append(PREVENCION.getOrDefault(e.enfermedad(), "reforzar la vigilancia"));
        return sb.toString();
    }

    /** Texto fijo, sin modelo de lenguaje, con los mismos hechos. */
    public static String plantilla(Explicacion e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.provincia()).append(" tiene riesgo ").append(e.nivel()).append(" de brote de ")
                .append(ENFERMEDAD.getOrDefault(e.enfermedad(), e.enfermedad())).append(" a ").append(e.horizonte())
                .append(" semanas (probabilidad ").append(porcentaje(e.probabilidad())).append(", umbral de alerta ")
                .append(porcentaje(e.umbral())).append(") según los datos de la semana ").append(e.semana())
                .append(" de ").append(e.anio()).append('.');
        List<ModeloLineal.Aporte> aFavor = e.aportes().stream().filter(a -> a.aporte() > 0).limit(3).toList();
        if (!aFavor.isEmpty()) {
            sb.append(" Lo que más sube el riesgo: ");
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

    /** Verdadero si cada cifra del texto aparece en los hechos (o es su redondeo a entero). */
    public static boolean soloCifrasDe(String texto, String hechos) {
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
