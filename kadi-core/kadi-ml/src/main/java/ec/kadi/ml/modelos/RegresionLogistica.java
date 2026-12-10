package ec.kadi.ml.modelos;

import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.LogisticRegression;

/** Regresión logística con regularización L2: el modelo lineal interpretable. */
public final class RegresionLogistica implements Candidato {

    @Override
    public String nombre() {
        return "regresion_logistica";
    }

    @Override
    public PipelineStage clasificador() {
        return new LogisticRegression()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setRegParam(0.01)
                .setElasticNetParam(0.0)
                .setMaxIter(200)
                .setStandardization(true);
    }
}
