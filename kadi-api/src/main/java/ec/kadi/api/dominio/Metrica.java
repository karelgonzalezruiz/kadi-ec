package ec.kadi.api.dominio;

/**
 * Desempeño de un modelo para una enfermedad y horizonte, en validación o en prueba. Cuenta como
 * aviso el riesgo medio o alto; {@code precisionAlto} es la precisión solo del riesgo alto.
 */
public record Metrica(
        String enfermedad,
        int horizonte,
        String modelo,
        String conjunto,
        boolean ganador,
        Double umbral,
        Double recall,
        Double precision,
        Double f1,
        Double f2,
        Double aucRoc,
        Double aucPr,
        Long vp,
        Long fp,
        Long fn,
        Long vn,
        Double tasaAlertas,
        Integer episodios,
        Integer detectados,
        Double anticipacionSemanas,
        String configuracion,
        Double precisionAlto) {
}
