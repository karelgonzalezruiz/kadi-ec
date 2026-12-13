package ec.kadi.ml.modelos;

import java.util.ArrayList;
import java.util.List;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.LogisticRegression;

/**
 * Regresión logística regularizada: el modelo lineal interpretable.
 *
 * @param regularizacion fuerza de la regularización (regParam)
 * @param mezclaL1 0 = solo L2 (ridge), 1 = solo L1 (lasso), intermedio = elastic net
 */
public record RegresionLogistica(double regularizacion, double mezclaL1) implements Candidato {

    public static final String NOMBRE = "regresion_logistica";

    public RegresionLogistica() {
        this(0.01, 0.0);
    }

    /**
     * Configuraciones que se comparan en la validación walk-forward: solo L2 (ridge), que conserva todas
     * las variables con su peso. Con L1, leptospirosis dejaba el clima en 0 por diferencias de milésimas
     * en la validación (AUC PR 0,113 frente a 0,111) y rendía menos en 2025–2026; así las dos enfermedades
     * usan las mismas variables.
     */
    public static List<Candidato> variantes() {
        List<Candidato> lista = new ArrayList<>();
        for (double reg : new double[] {0.01, 0.05, 0.1, 0.2, 0.5}) {
            lista.add(new RegresionLogistica(reg, 0.0));
        }
        return lista;
    }

    @Override
    public String nombre() {
        return NOMBRE;
    }

    @Override
    public String configuracion() {
        return "regParam=" + regularizacion + ", elasticNet=" + mezclaL1;
    }

    @Override
    public PipelineStage clasificador() {
        return new LogisticRegression()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setRegParam(regularizacion)
                .setElasticNetParam(mezclaL1)
                .setMaxIter(300)
                .setStandardization(true);
    }
}
