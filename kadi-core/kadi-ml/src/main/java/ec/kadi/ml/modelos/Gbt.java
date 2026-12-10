package ec.kadi.ml.modelos;

import java.util.List;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.GBTClassifier;

/**
 * Gradient-Boosted Trees de MLlib.
 *
 * @param iteraciones número de árboles que se suman
 * @param profundidad profundidad máxima de cada árbol
 * @param paso tasa de aprendizaje
 */
public record Gbt(int iteraciones, int profundidad, double paso) implements Candidato {

    public static final String NOMBRE = "gbt";

    public Gbt() {
        this(60, 4, 0.1);
    }

    /** Configuraciones que se comparan en la validación walk-forward. */
    public static List<Candidato> variantes() {
        return List.of(
                new Gbt(60, 3, 0.1),
                new Gbt(60, 4, 0.1),
                new Gbt(120, 3, 0.05));
    }

    @Override
    public String nombre() {
        return NOMBRE;
    }

    @Override
    public String configuracion() {
        return "maxIter=" + iteraciones + ", maxDepth=" + profundidad + ", stepSize=" + paso;
    }

    @Override
    public PipelineStage clasificador() {
        return new GBTClassifier()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setMaxIter(iteraciones)
                .setMaxDepth(profundidad)
                .setStepSize(paso)
                .setSubsamplingRate(0.8)
                .setMinInstancesPerNode(5)
                .setSeed(2026);
    }
}
