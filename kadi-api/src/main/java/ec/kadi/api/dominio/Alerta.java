package ec.kadi.api.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Alerta de riesgo de brote que publica el streaming en {@code alertas-riesgo}: la
 * probabilidad de que una provincia esté en brote dentro de {@code horizonteSemanas}.
 *
 * @param recibida momento en que la API la recibió de Kafka (nulo antes de registrarla)
 */
public record Alerta(
        String provincia,
        String codProv,
        int anio,
        int semanaEpi,
        String enfermedad,
        int horizonteSemanas,
        double probabilidad,
        String nivel,
        int ranking,
        List<String> factores,
        Double casosSemana,
        String modelo,
        Double umbral,
        String generado,
        Instant recibida) {

    public static final Set<String> NIVELES = Set.of("alto", "medio", "bajo");

    public Alerta {
        factores = factores == null ? List.of() : List.copyOf(factores);
    }

    /** Motivo por el que la alerta no es válida, o {@code null} si lo es. */
    public String problema() {
        if (codProv == null || codProv.isBlank()) {
            return "sin código de provincia";
        }
        if (!Enfermedades.esValida(enfermedad)) {
            return "enfermedad desconocida: " + enfermedad;
        }
        if (!(probabilidad >= 0 && probabilidad <= 1)) {
            return "probabilidad fuera de [0, 1]: " + probabilidad;
        }
        if (!NIVELES.contains(nivel)) {
            return "nivel desconocido: " + nivel;
        }
        if (horizonteSemanas < 1 || semanaEpi < 1 || semanaEpi > 53) {
            return "horizonte o semana inválidos";
        }
        return null;
    }

    public Alerta recibidaEn(Instant momento) {
        return new Alerta(provincia, codProv, anio, semanaEpi, enfermedad, horizonteSemanas, probabilidad, nivel,
                ranking, factores, casosSemana, modelo, umbral, generado, momento);
    }
}
