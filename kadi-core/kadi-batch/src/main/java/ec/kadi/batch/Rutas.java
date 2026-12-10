package ec.kadi.batch;

/**
 * Ubicación de las zonas del data lake.
 *
 * @param raw zona de datos crudos (por ejemplo, hdfs://namenode:8020/raw)
 * @param processed zona de datos procesados
 */
public record Rutas(String raw, String processed) {

    public String raw(String relativa) {
        return raw + "/" + relativa;
    }

    public String processed(String relativa) {
        return processed + "/" + relativa;
    }
}
