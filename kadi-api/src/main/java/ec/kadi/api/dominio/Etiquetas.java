package ec.kadi.api.dominio;

import java.util.Map;

/** Nombres legibles de las variables del modelo, para el dashboard, Telegram y Ollama. */
public final class Etiquetas {

    private static final Map<String, String> NOMBRES = Map.ofEntries(
            Map.entry("casos", "casos de la semana"),
            Map.entry("tasa_100k", "casos por 100 000 habitantes"),
            Map.entry("casos_lag1", "casos de hace 1 semana"),
            Map.entry("casos_lag2", "casos de hace 2 semanas"),
            Map.entry("casos_lag3", "casos de hace 3 semanas"),
            Map.entry("casos_lag4", "casos de hace 4 semanas"),
            Map.entry("tasa_lag1", "tasa de hace 1 semana"),
            Map.entry("tasa_lag2", "tasa de hace 2 semanas"),
            Map.entry("tasa_lag3", "tasa de hace 3 semanas"),
            Map.entry("tasa_lag4", "tasa de hace 4 semanas"),
            Map.entry("casos_acum_4s", "casos de las 4 semanas anteriores"),
            Map.entry("razon_umbral", "casos de la semana frente a lo normal para la época"),
            Map.entry("brote", "brote en curso esta semana"),
            Map.entry("log_casos", "casos de la semana (escala logarítmica)"),
            Map.entry("log_casos_lag1", "casos de hace 1 semana (escala logarítmica)"),
            Map.entry("tendencia_1s", "subida de casos frente a la semana anterior"),
            Map.entry("tendencia_4s", "subida de casos frente al promedio de 4 semanas"),
            Map.entry("brote_lag1", "brote la semana anterior"),
            Map.entry("razon_umbral_lag1", "casos de hace 1 semana frente a lo normal para la época"),
            Map.entry("semanas_desde_brote", "semanas desde el último brote"),
            Map.entry("lluvia_mm", "lluvia de la semana"),
            Map.entry("lluvia_lag1", "lluvia de hace 1 semana"),
            Map.entry("lluvia_lag2", "lluvia de hace 2 semanas"),
            Map.entry("lluvia_lag3", "lluvia de hace 3 semanas"),
            Map.entry("lluvia_lag4", "lluvia de hace 4 semanas"),
            Map.entry("lluvia_acum_2s", "lluvia de las 2 semanas anteriores"),
            Map.entry("lluvia_acum_4s", "lluvia de las 4 semanas anteriores"),
            Map.entry("lluvia_anomalia", "lluvia frente a lo normal para la época"),
            Map.entry("agua_estancada_pct", "agua estancada detectada por radar"),
            Map.entry("agua_lag1", "agua estancada de hace 1 semana"),
            Map.entry("agua_lag2", "agua estancada de hace 2 semanas"),
            Map.entry("agua_max_4s", "máximo de agua estancada en 4 semanas"),
            Map.entry("temp_media_c", "temperatura media"),
            Map.entry("humedad_media_pct", "humedad media"),
            Map.entry("temp_lag1", "temperatura de hace 1 semana"),
            Map.entry("humedad_lag1", "humedad de hace 1 semana"),
            Map.entry("temp_media_4s", "temperatura de las 4 semanas anteriores"),
            Map.entry("humedad_media_4s", "humedad de las 4 semanas anteriores"),
            Map.entry("densidad_hab_km2", "densidad de población"),
            Map.entry("vecinos_tasa_lag1", "casos en provincias vecinas"),
            Map.entry("sin_semana", "época del año"),
            Map.entry("cos_semana", "época del año"));

    private Etiquetas() {
    }

    public static String de(String variable) {
        return NOMBRES.getOrDefault(variable, variable.replace('_', ' '));
    }
}
