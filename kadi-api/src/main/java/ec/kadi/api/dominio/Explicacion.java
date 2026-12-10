package ec.kadi.api.dominio;

import java.util.List;

/**
 * Por qué una provincia tiene el riesgo que tiene en una semana, según la regresión
 * logística de producción (el modelo explicable).
 *
 * @param aportes todas las variables, de la que más mueve el riesgo a la que menos
 */
public record Explicacion(
        String enfermedad,
        int horizonte,
        String codProvincia,
        String provincia,
        int anio,
        int semana,
        double probabilidad,
        String nivel,
        double umbral,
        List<ModeloLineal.Aporte> aportes) {
}
