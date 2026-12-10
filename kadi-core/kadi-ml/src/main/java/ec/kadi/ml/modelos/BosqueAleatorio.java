package ec.kadi.ml.modelos;

import java.util.List;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.classification.RandomForestClassifier;

/**
 * Random Forest de MLlib.
 *
 * @param arboles número de árboles
 * @param profundidad profundidad máxima de cada árbol
 * @param minimoPorHoja observaciones mínimas en cada hoja
 */
public record BosqueAleatorio(int arboles, int profundidad, int minimoPorHoja) implements Candidato {

    public static final String NOMBRE = "random_forest";

    public BosqueAleatorio() {
        this(150, 8, 5);
    }

    /** Configuraciones que se comparan en la validación walk-forward. */
    public static List<Candidato> variantes() {
        return List.of(
                new BosqueAleatorio(200, 6, 10),
                new BosqueAleatorio(200, 8, 5),
                new BosqueAleatorio(200, 12, 5));
    }

    @Override
    public String nombre() {
        return NOMBRE;
    }

    @Override
    public String configuracion() {
        return "numTrees=" + arboles + ", maxDepth=" + profundidad + ", minInstancesPerNode=" + minimoPorHoja;
    }

    @Override
    public PipelineStage clasificador() {
        return new RandomForestClassifier()
                .setFeaturesCol(FEATURES)
                .setLabelCol(LABEL)
                .setWeightCol(PESO)
                .setNumTrees(arboles)
                .setMaxDepth(profundidad)
                .setMinInstancesPerNode(minimoPorHoja)
                .setFeatureSubsetStrategy("sqrt")
                .setSeed(2026);
    }
}
