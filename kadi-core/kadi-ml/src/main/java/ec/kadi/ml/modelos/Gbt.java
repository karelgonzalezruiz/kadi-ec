package ec.kadi.ml.modelos;

import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.GBTClassifier;

/** Gradient-Boosted Trees de MLlib. */
public final class Gbt implements Candidato {

    @Override
    public String nombre() {
        return "gbt";
    }

    @Override
    public PipelineStage clasificador() {
        return new GBTClassifier()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setMaxIter(60)
                .setMaxDepth(4)
                .setStepSize(0.1)
                .setSubsamplingRate(0.8)
                .setMinInstancesPerNode(5)
                .setSeed(2026);
    }
}
