package ec.kadi.streaming;

import ec.kadi.common.Provincias;
import java.util.Map;
import java.util.Set;

/**
 * Reglas de calidad de los mensajes que llegan por Kafka. Un mensaje que no las cumple no
 * entra al modelo: se publica en {@code ingesta-errores} (dead letter queue) con el motivo.
 */
final class Validacion {

    static final String TOPICO_ERRORES = "ingesta-errores";
    static final String SIN_HISTORICO = "semana sin histórico: corra primero la ingesta y el batch";

    private static final Set<String> ENFERMEDADES = Set.of("dengue", "leptospirosis");

    private Validacion() {
    }

    /** Motivo del rechazo, o nulo si el mensaje es válido. {@code campos} nulo = JSON ilegible. */
    static String motivo(String topico, Map<String, Object> campos) {
        if (campos == null) {
            return "JSON ilegible";
        }
        Object cod = campos.get("cod_prov");
        if (!(cod instanceof String c) || Provincias.porCodigo(c).isEmpty()) {
            return "provincia desconocida: " + cod;
        }
        if (!entre(campos.get("anio"), 2000, 2100)) {
            return "año inválido: " + campos.get("anio");
        }
        if (!entre(campos.get("semana_epi"), 1, 53)) {
            return "semana epidemiológica inválida: " + campos.get("semana_epi");
        }
        return switch (topico) {
            case "casos-reportados" -> {
                if (!ENFERMEDADES.contains(String.valueOf(campos.get("enfermedad")))) {
                    yield "enfermedad desconocida: " + campos.get("enfermedad");
                }
                yield entre(campos.get("casos"), 0, 100_000) ? null : "casos fuera de rango: " + campos.get("casos");
            }
            case "clima" -> {
                if (!nuloOEntre(campos.get("temp_media_c"), -10, 45)) {
                    yield "temperatura fuera de rango: " + campos.get("temp_media_c");
                }
                if (!nuloOEntre(campos.get("humedad_media_pct"), 0, 100)) {
                    yield "humedad fuera de rango: " + campos.get("humedad_media_pct");
                }
                yield nuloOEntre(campos.get("lluvia_mm"), 0, 2_000) ? null : "lluvia fuera de rango: " + campos.get("lluvia_mm");
            }
            case "satelite-agua" -> {
                if (!nuloOEntre(campos.get("agua_pct"), 0, 100)) {
                    yield "agua estancada fuera de rango: " + campos.get("agua_pct");
                }
                yield nuloOEntre(campos.get("cobertura_pct"), 0, 100) ? null : "cobertura fuera de rango: " + campos.get("cobertura_pct");
            }
            default -> "tópico desconocido: " + topico;
        };
    }

    private static boolean entre(Object v, double min, double max) {
        return v instanceof Number n && !Double.isNaN(n.doubleValue()) && n.doubleValue() >= min && n.doubleValue() <= max;
    }

    private static boolean nuloOEntre(Object v, double min, double max) {
        return v == null || entre(v, min, max);
    }
}
