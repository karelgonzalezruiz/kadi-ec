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

    /** Familia del modelo (regresion_logistica, random_forest, gbt). */
    String nombre();

    /** Hiperparámetros de esta configuración, legibles. */
    String configuracion();

    PipelineStage clasificador();

    /** Configuración por defecto de cada familia, en el orden en que se reportan. */
    static List<Candidato> todos() {
        return List.of(new RegresionLogistica(), new BosqueAleatorio(), new Gbt());
    }

    /** Configuraciones de cada familia que compiten en el ajuste de hiperparámetros. */
    static List<List<Candidato>> variantesPorFamilia() {
        return List.of(RegresionLogistica.variantes(), BosqueAleatorio.variantes(), Gbt.variantes());
    }
}
