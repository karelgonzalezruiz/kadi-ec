package ec.kadi.api.dominio;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Hechos, instrucciones y plantilla del resumen del boletín semanal. */
public final class TextoBoletin {

    public static final String SISTEMA = """
            Eres epidemiólogo del sistema de alerta temprana KADI del Ecuador y redactas el resumen \
            ejecutivo del boletín semanal para las direcciones de salud.
            Reglas:
            - Usa solo los hechos que te doy. No inventes cifras, fechas, causas ni lugares.
            - Toda cifra que escribas debe aparecer tal cual en los hechos.
            - Un solo párrafo de 4 o 5 frases, sin títulos, listas ni markdown.
            - Orden: situación de la semana en el país, tendencia frente a la semana anterior, \
            pronóstico de riesgo y provincias prioritarias, y la acción preventiva indicada.
            - Tono técnico y sobrio; no alarmes ni des recomendaciones médicas individuales.""";

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-EC"));

    private TextoBoletin() {
    }

    /** Datos de la semana que resumen el boletín (los mismos para Ollama y para la plantilla). */
    record Datos(String enfermedad, int horizonte, int anio, int semana, String rango, Double casos, Double casosPrevios,
                 Integer enBrote, long altas, long medias, List<RiesgoProvincia> primeras) {
    }

    static Datos datos(Boletin b) {
        PuntoSerie actual = b.serie().isEmpty() ? null : b.serie().get(b.serie().size() - 1);
        PuntoSerie previa = b.serie().size() < 2 ? null : b.serie().get(b.serie().size() - 2);
        boolean esLaSemana = actual != null && actual.anio() == b.anio() && actual.semana() == b.semana();
        String rango = b.inicio() == null || b.fin() == null ? null
                : "del " + FECHA.format(b.inicio()) + " al " + FECHA.format(b.fin());
        return new Datos(b.enfermedad(), b.horizonte(), b.anio(), b.semana(), rango,
                esLaSemana ? actual.casos() : null, esLaSemana && previa != null ? previa.casos() : null,
                esLaSemana ? actual.provinciasEnBrote() : null, b.enNivel("alto"), b.enNivel("medio"),
                b.provincias().stream().limit(3).toList());
    }

    public static String hechos(Boletin b) {
        Datos d = datos(b);
        StringBuilder sb = new StringBuilder();
        sb.append("Enfermedad: ").append(d.enfermedad()).append('\n');
        sb.append("Semana epidemiológica: ").append(d.semana()).append(" de ").append(d.anio());
        if (d.rango() != null) {
            sb.append(" (").append(d.rango()).append(')');
        }
        sb.append('\n');
        if (d.casos() != null) {
            sb.append("Casos notificados en el país esta semana: ").append(TextoExplicacion.cifra(d.casos())).append('\n');
        }
        if (d.casos() != null && d.casosPrevios() != null) {
            sb.append("Casos la semana anterior: ").append(TextoExplicacion.cifra(d.casosPrevios())).append('\n');
            if (d.casosPrevios() > 0) {
                double cambio = (d.casos() - d.casosPrevios()) / d.casosPrevios() * 100;
                sb.append("Cambio frente a la semana anterior: ").append(cambio >= 0 ? "subida de " : "bajada de ")
                        .append(TextoExplicacion.cifra(Math.abs(cambio))).append(" %\n");
            }
        }
        if (d.enBrote() != null) {
            sb.append("Provincias en brote esta semana (casos sobre el canal endémico): ").append(d.enBrote()).append('\n');
        }
        sb.append("Pronóstico a ").append(d.horizonte()).append(" semanas: ").append(d.altas())
                .append(" provincias en riesgo alto y ").append(d.medias()).append(" en riesgo medio, de 24\n");
        if (!d.primeras().isEmpty()) {
            sb.append("Provincias con mayor probabilidad de brote:\n");
            for (RiesgoProvincia p : d.primeras()) {
                sb.append("- ").append(p.provincia()).append(": ").append(TextoExplicacion.porcentaje(p.probabilidad()))
                        .append(", riesgo ").append(p.nivel()).append('\n');
            }
        }
        sb.append("Acción preventiva: ").append(TextoExplicacion.prevencion(d.enfermedad()));
        return sb.toString();
    }

    public static String plantilla(Boletin b) {
        Datos d = datos(b);
        StringBuilder sb = new StringBuilder();
        sb.append("En la semana epidemiológica ").append(d.semana()).append(" de ").append(d.anio());
        if (d.rango() != null) {
            sb.append(" (").append(d.rango()).append(')');
        }
        if (d.casos() != null) {
            sb.append(" se notificaron ").append(TextoExplicacion.cifra(d.casos())).append(" casos de ").append(d.enfermedad())
                    .append(" en el país");
            if (d.casosPrevios() != null) {
                sb.append(", frente a ").append(TextoExplicacion.cifra(d.casosPrevios())).append(" la semana anterior");
            }
        } else {
            sb.append(" no hay casos notificados todavía para ").append(d.enfermedad());
        }
        sb.append('.');
        if (d.enBrote() != null) {
            sb.append(" ").append(d.enBrote()).append(d.enBrote() == 1 ? " provincia está" : " provincias están")
                    .append(" sobre su canal endémico.");
        }
        sb.append(" El pronóstico a ").append(d.horizonte()).append(" semanas ubica ").append(d.altas())
                .append(" provincias en riesgo alto y ").append(d.medias()).append(" en riesgo medio");
        if (!d.primeras().isEmpty()) {
            sb.append("; las de mayor probabilidad son ");
            for (int i = 0; i < d.primeras().size(); i++) {
                RiesgoProvincia p = d.primeras().get(i);
                sb.append(i == 0 ? "" : i == d.primeras().size() - 1 ? " y " : ", ").append(p.provincia())
                        .append(" (").append(TextoExplicacion.porcentaje(p.probabilidad())).append(')');
            }
        }
        sb.append(". Se recomienda ").append(TextoExplicacion.prevencion(d.enfermedad())).append('.');
        return sb.toString();
    }
}
