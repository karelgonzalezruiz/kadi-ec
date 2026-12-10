package ec.kadi.api.dominio;

/**
 * Riesgo estimado por el modelo para una provincia en una semana: probabilidad de que esté
 * en brote {@code horizonte} semanas después, con los datos observados de esa semana.
 *
 * @param broteReal 1 si el brote ocurrió de verdad en la semana objetivo, 0 si no, nulo si aún no se sabe
 */
public record RiesgoProvincia(
        String codProvincia,
        String provincia,
        String region,
        int anio,
        int semana,
        int horizonte,
        double probabilidad,
        String nivel,
        int ranking,
        Integer broteReal,
        Double casos,
        Double tasa100k,
        Double umbral,
        Double lluviaMm,
        Double aguaEstancadaPct) {
}
