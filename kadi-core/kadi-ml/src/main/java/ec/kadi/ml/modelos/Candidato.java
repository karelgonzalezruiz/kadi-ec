package ec.kadi.ml.modelos;

import java.util.List;
import org.apache.spark.ml.PipelineStage;

/**
 * Modelo candidato (patrón Strategy). Cada estrategia entrega su clasificador de MLlib ya
 * configurado con las columnas {@code features}, {@code label} y {@code peso}; el resto del
 * pipeline (imputación, codificación y ensamblado) es común.
 */
public interface Candidato {

    String LABEL = "label";
    String FEATURES = "features";
    String PESO = "peso";

    String nombre();

    PipelineStage clasificador();

    /** Los candidatos que compiten, en el orden en que se reportan. */
    static List<Candidato> todos() {
        return List.of(new RegresionLogistica(), new BosqueAleatorio(), new Gbt());
    }
}
