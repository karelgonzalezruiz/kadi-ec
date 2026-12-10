package ec.kadi.ml.modelos;

import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.RandomForestClassifier;

/** Random Forest de MLlib. */
public final class BosqueAleatorio implements Candidato {

    @Override
    public String nombre() {
        return "random_forest";
    }

    @Override
    public PipelineStage clasificador() {
        return new RandomForestClassifier()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setNumTrees(150)
                .setMaxDepth(8)
                .setMinInstancesPerNode(5)
                .setFeatureSubsetStrategy("sqrt")
                .setSeed(2026);
    }
}
