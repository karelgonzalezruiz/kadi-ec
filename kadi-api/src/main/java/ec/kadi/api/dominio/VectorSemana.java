package ec.kadi.api.dominio;

import java.util.Map;

/** Variables del modelo observadas en una provincia y semana (sin imputar). */
public record VectorSemana(String codProvincia, String provincia, String region, int anio, int semana,
                           Map<String, Double> valores) {

    public VectorSemana {
        valores = Map.copyOf(valores);
    }
}
