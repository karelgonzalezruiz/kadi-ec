package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Textos del boletín semanal. Los puntos clave, las recomendaciones y la confiabilidad se
 * arman con los datos; el análisis lo redacta el modelo de lenguaje con los mismos hechos
 * (y si no responde o inventa una cifra, se usa {@link #plantilla}).
 */
public final class TextoBoletin {

    public static final String SISTEMA = """
            Eres epidemiólogo del sistema de alerta temprana KADI del Ecuador y redactas el análisis \
            del boletín epidemiológico semanal, que leen las direcciones de salud y el público.
            Reglas:
            - Usa solo los hechos que te doy. No inventes cifras, fechas, causas ni lugares.
            - Toda cifra que escribas debe aparecer tal cual en los hechos y siempre en números (24, no veinticuatro).
            - Un solo párrafo de 4 frases y no más de 85 palabras, sin títulos, listas ni markdown.
            - Escribe las semanas con sus fechas (por ejemplo, "la semana del 22 al 28 de noviembre"), \
            nunca como "semana epidemiológica" con número.
            - Copia las comparaciones tal como están en los hechos ("19 % más que la semana anterior"); no las \
            reescribas con "superior a", "inferior a" ni "equivale a". Di siempre "provincias", no "zonas" ni "regiones".
            - Lenguaje formal y claro para quien no es estadístico: no menciones umbrales, modelos, \
            coeficientes ni variables; el único porcentaje de riesgo es la probabilidad de cada provincia.
            - Orden: cómo cambiaron los casos frente a la semana anterior; cuántas provincias ya están en brote; \
            las provincias con más probabilidad de brote en la semana del pronóstico; la acción preventiva.
            - Tercera persona y tono sereno: no uses palabras como crítico, alarmante, grave o urgente, \
            ni des recomendaciones médicas individuales.""";

    private static final Map<String, String> NOMBRE = Map.of("dengue", "dengue", "leptospirosis", "leptospirosis");

    /** Acciones de salud pública por nivel de riesgo (no son indicaciones médicas individuales). */
    private static final Map<String, Map<String, String>> RECOMENDACIONES = Map.of(
            "dengue", Map.of(
                    "alto", "Intensificar la eliminación de criaderos de mosquitos y el control focalizado del vector, "
                            + "alertar a las unidades de salud para detectar y notificar casos a tiempo y reforzar la "
                            + "comunicación a la comunidad.",
                    "medio", "Revisar cada semana la evolución de los casos, organizar jornadas de eliminación de "
                            + "recipientes con agua y verificar insumos y personal para el control del vector.",
                    "bajo", "Mantener la vigilancia de rutina y las acciones permanentes de control del mosquito."),
            "leptospirosis", Map.of(
                    "alto", "Alertar a las unidades de salud sobre la sospecha en personas expuestas a agua de "
                            + "inundación o lodo, reforzar el control de roedores y difundir el uso de botas y guantes.",
                    "medio", "Vigilar las zonas inundables y las actividades de riesgo (agricultura, limpieza de "
                            + "canales y alcantarillas) y preparar el control de roedores.",
                    "bajo", "Mantener la vigilancia de rutina y el manejo adecuado de basura y agua."));

    private TextoBoletin() {
    }

    /**
     * Hechos que recibe el modelo de lenguaje para el análisis. El acumulado y la comparación con
     * el año pasado se dejan fuera: ya están en los puntos clave y el análisis no los repite.
     */
    public static String hechos(Boletin.Seccion s, int horizonte) {
        Comparacion c = s.comparacion();
        StringBuilder sb = new StringBuilder();
        sb.append("Enfermedad: ").append(nombre(s.enfermedad())).append('\n');
        sb.append("Semana de los datos: ").append(TextoExplicacion.rango(s.inicio())).append('\n');
        if (c.casos() != null) {
            sb.append("Casos notificados en el país esa semana: ").append(entero(c.casos()));
            if (c.estimada()) {
                sb.append(" (cifra estimada: el MSP no publicó gaceta esa semana)");
            }
            sb.append('\n');
        }
        if (c.semanaAnterior() != null) {
            sb.append("Casos la semana anterior: ").append(entero(c.semanaAnterior()))
                    .append(c.anteriorEstimada() ? " (cifra estimada)" : "").append('\n');
            if (c.cambioSemanal() != null) {
                sb.append("Comparación: los casos de la semana son ").append(frente(c.cambioSemanal(), "la semana anterior"))
                        .append('\n');
            }
        }
        if (c.provinciasEnBrote() != null) {
            sb.append("Provincias en brote esa semana (más casos de lo normal para la época): ")
                    .append(c.provinciasEnBrote()).append(" de 24\n");
        }
        sb.append("Semana del pronóstico: ").append(TextoExplicacion.rango(s.inicioPronostico(horizonte))).append('\n');
        sb.append("Provincias en riesgo alto de brote: ").append(s.enNivel("alto")).append("; en riesgo medio: ")
                .append(s.enNivel("medio")).append("; de 24\n");
        List<RiesgoProvincia> primeras = s.provincias().stream().limit(3).toList();
        if (!primeras.isEmpty()) {
            sb.append("Provincias con mayor probabilidad de brote:\n");
            for (RiesgoProvincia p : primeras) {
                sb.append("- ").append(p.provincia()).append(": ").append(TextoExplicacion.porcentaje(p.probabilidad()))
                        .append(", riesgo ").append(p.nivel()).append('\n');
            }
        }
        sb.append("Acción preventiva: ").append(TextoExplicacion.prevencion(s.enfermedad()));
        return sb.toString();
    }

    /**
     * Falso si el texto compara con giros en los que el modelo de lenguaje se equivoca ("cifra
     * inferior al 32 %" por "32 % menos"): las cifras existen, pero la frase dice otra cosa.
     */
    public static boolean comparaBien(String texto) {
        return !COMPARACION_DUDOSA.matcher(texto).find();
    }

    private static final java.util.regex.Pattern COMPARACION_DUDOSA = java.util.regex.Pattern.compile(
            "(inferior|superior|menor|mayor|equivalente?|equivale)(es)?\\s+(al|a)\\s+(un\\s+)?\\d",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Análisis de respaldo, con los mismos datos que {@link #hechos}. */
    public static String plantilla(Boletin.Seccion s, int horizonte) {
        Comparacion c = s.comparacion();
        List<String> frases = new ArrayList<>();
        if (c.casos() != null && c.cambioSemanal() != null) {
            frases.add("Los casos de la semana son " + frente(c.cambioSemanal(), "la semana anterior") + ": pasaron de "
                    + entero(c.semanaAnterior()) + " a " + entero(c.casos()) + ".");
        }
        if (c.provinciasEnBrote() != null && c.provinciasEnBrote() > 0) {
            frases.add(c.provinciasEnBrote() == 1
                    ? "De las 24 provincias, 1 ya tiene más casos de lo normal para la época."
                    : "De las 24 provincias, " + c.provinciasEnBrote() + " ya tienen más casos de lo normal para la época.");
        }
        List<RiesgoProvincia> primeras = s.provincias().stream().limit(3).toList();
        if (primeras.size() == 3) {
            frases.add("Para la semana " + TextoExplicacion.rango(s.inicioPronostico(horizonte))
                    + ", la probabilidad de brote es más alta en " + conProbabilidad(primeras.get(0)) + ", "
                    + conProbabilidad(primeras.get(1)) + " y " + conProbabilidad(primeras.get(2)) + ".");
        }
        frases.add("Se recomienda " + TextoExplicacion.prevencion(s.enfermedad()) + ".");
        return String.join(" ", frases);
    }

    private static String conProbabilidad(RiesgoProvincia p) {
        return p.provincia() + " (" + TextoExplicacion.porcentaje(p.probabilidad()) + ")";
    }

    /** Tres frases con los datos de la semana: casos, acumulado del año y pronóstico. */
    public static List<String> puntosClave(Boletin.Seccion s, int horizonte) {
        Comparacion c = s.comparacion();
        String enfermedad = nombre(s.enfermedad());
        List<String> frases = new ArrayList<>();
        if (c.casos() == null) {
            frases.add("Todavía no hay casos notificados de " + enfermedad + " para la semana "
                    + TextoExplicacion.rango(s.inicio()) + ".");
        } else {
            StringBuilder f = new StringBuilder("Se notificaron ").append(entero(c.casos())).append(" casos de ")
                    .append(enfermedad).append(" en el país la semana ").append(TextoExplicacion.rango(s.inicio()));
            if (c.estimada()) {
                f.append(" (cifra estimada)");
            }
            List<String> comparaciones = new ArrayList<>();
            if (c.cambioSemanal() != null) {
                comparaciones.add(frente(c.cambioSemanal(), "la semana anterior")
                        + (c.anteriorEstimada() ? " (cifra estimada)" : ""));
            }
            if (c.cambioAnual() != null) {
                comparaciones.add(frente(c.cambioAnual(), "la misma semana de " + (c.anio() - 1))
                        + (c.pasadaEstimada() ? " (cifra estimada)" : ""));
            }
            if (!comparaciones.isEmpty()) {
                f.append(", ").append(String.join(" y ", comparaciones));
            }
            frases.add(f.append('.').toString());
        }
        if (c.acumulado() != null) {
            StringBuilder f = new StringBuilder("En lo que va de ").append(c.anio()).append(" se acumulan ")
                    .append(entero(c.acumulado())).append(" casos");
            if (c.cambioAcumulado() != null) {
                f.append(", ").append(frente(c.cambioAcumulado(), "a la misma fecha de " + (c.anio() - 1)));
            }
            frases.add(f.append('.').toString());
        }
        long altas = s.enNivel("alto");
        long medias = s.enNivel("medio");
        StringBuilder f = new StringBuilder("Para la semana ").append(TextoExplicacion.rango(s.inicioPronostico(horizonte)))
                .append(", ");
        if (altas == 0) {
            f.append("ninguna provincia tiene riesgo alto de brote");
        } else {
            f.append(altas).append(altas == 1 ? " provincia tiene" : " provincias tienen").append(" riesgo alto de brote");
        }
        f.append(medias == 0 ? "" : " y " + medias + " riesgo medio");
        if (!s.provincias().isEmpty()) {
            RiesgoProvincia p = s.provincias().get(0);
            f.append("; la de mayor probabilidad es ").append(p.provincia()).append(" (")
                    .append(TextoExplicacion.porcentaje(p.probabilidad())).append(')');
        }
        frases.add(f.append('.').toString());
        return frases;
    }

    /** Qué hacer en las provincias de cada nivel de riesgo. */
    public static String recomendacion(String enfermedad, String nivel) {
        return RECOMENDACIONES.getOrDefault(enfermedad, RECOMENDACIONES.get("dengue")).get(nivel);
    }

    /**
     * Qué tan bien anticipa el pronóstico, en palabras simples, con la prueba fuera de muestra
     * (semanas que el sistema no usó para aprender).
     */
    public static String confiabilidad(Metrica m, String enfermedad) {
        if (m == null || m.episodios() == null || m.episodios() == 0 || m.detectados() == null) {
            return "Todavía no hay una evaluación del pronóstico para " + nombre(enfermedad) + ".";
        }
        StringBuilder sb = new StringBuilder("Con los datos de 2025 y 2026, que el sistema no usó para aprender, KADI anticipó ")
                .append(m.detectados()).append(" de los ").append(m.episodios()).append(" brotes de ")
                .append(nombre(enfermedad)).append(" (").append(Math.round(10.0 * m.detectados() / m.episodios()))
                .append(" de cada 10)");
        if (m.anticipacionSemanas() != null) {
            sb.append(", en promedio unas ").append(Math.round(m.anticipacionSemanas()))
                    .append(" semanas antes de que empezaran");
        }
        sb.append('.');
        if (m.precision() != null) {
            long de10 = Math.max(1, Math.round(m.precision() * 10));
            sb.append(" De cada 10 alertas de riesgo alto, ").append(de10 == 5 ? "la mitad terminó" : "unas " + de10 + " terminaron")
                    .append(" en brote.");
        }
        return sb.toString();
    }

    /** "12 % menos que la semana anterior", "igual que…" o "31 % más que…". */
    static String frente(double cambio, String referencia) {
        long redondo = Math.round(Math.abs(cambio));
        if (redondo == 0) {
            return "casi igual que " + referencia;
        }
        return redondo + " % " + (cambio > 0 ? "más" : "menos") + " que " + referencia;
    }

    /** Número entero con espacio fino entre miles desde 10 000, como recomienda la RAE ("45 210"). */
    public static String entero(double x) {
        long n = Math.round(x);
        String s = Long.toString(Math.abs(n));
        if (s.length() >= 5) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                if (i > 0 && (s.length() - i) % 3 == 0) {
                    sb.append((char) 0x00A0);
                }
                sb.append(s.charAt(i));
            }
            s = sb.toString();
        }
        return (n < 0 ? "−" : "") + s;
    }

    public static String nombre(String enfermedad) {
        return NOMBRE.getOrDefault(enfermedad, enfermedad);
    }
}
