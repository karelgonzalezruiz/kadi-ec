package ec.kadi.ml;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ec.kadi.ml.modelos.Candidato;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.spark.ml.PipelineStage;
import org.apache.spark.ml.param.Param;
import org.apache.spark.sql.Row;

/**
 * Registra cada entrenamiento en MLflow por su API REST: una corrida principal y, dentro de
 * ella, una corrida por enfermedad, horizonte y modelo con sus hiperparámetros y las métricas
 * de validación y de prueba.
 *
 * <p>MLflow es opcional (no corre en el perfil ligero): si no responde, se avisa y el
 * entrenamiento termina igual.
 */
final class Mlflow {

    static final String EXPERIMENTO = "kadi-brotes";

    /** Métricas que se registran y su posición en las filas de MlApp (ESQUEMA_METRICAS). */
    private static final Map<String, Integer> METRICAS = new LinkedHashMap<>();

    static {
        String[] nombres = {"umbral", "recall", "precision", "f1", "f2", "auc_roc", "auc_pr"};
        for (int i = 0; i < nombres.length; i++) {
            METRICAS.put(nombres[i], 5 + i);
        }
        METRICAS.put("tasa_alertas", 16);
        METRICAS.put("anticipacion_semanas", 19);
    }

    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json = new ObjectMapper();

    Mlflow(String url) {
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Registra el entrenamiento completo; nunca lanza excepción. */
    void registrar(List<Row> metricas, List<Row> elegidos, Map<String, String> datos) {
        try {
            String experimento = experimento();
            long ahora = System.currentTimeMillis();
            String nombre = "entrenamiento " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            String principal = crearCorrida(experimento, nombre, ahora, null);
            Map<String, String> parametros = new LinkedHashMap<>(datos);
            for (Row e : elegidos) {
                parametros.put("ganador_" + e.getString(0) + "_h" + e.getInt(1), e.getString(2));
            }
            registrarLote(principal, parametros, Map.of(), Map.of());
            terminar(principal);

            Map<String, Map<String, Row>> porModelo = new LinkedHashMap<>();
            for (Row m : metricas) {
                String clave = m.getString(0) + " h" + m.getInt(1) + " " + m.getString(2);
                porModelo.computeIfAbsent(clave, k -> new LinkedHashMap<>()).put(m.getString(3), m);
            }
            for (Map.Entry<String, Map<String, Row>> e : porModelo.entrySet()) {
                Row cualquiera = e.getValue().values().iterator().next();
                String corrida = crearCorrida(experimento, e.getKey(), ahora, principal);
                Map<String, String> p = new LinkedHashMap<>();
                p.put("enfermedad", cualquiera.getString(0));
                p.put("horizonte", String.valueOf(cualquiera.getInt(1)));
                p.put("modelo", cualquiera.getString(2));
                p.putAll(hiperparametros(cualquiera.getString(2)));
                Map<String, Double> valores = new LinkedHashMap<>();
                for (Map.Entry<String, Row> conjunto : e.getValue().entrySet()) {
                    Row r = conjunto.getValue();
                    for (Map.Entry<String, Integer> metrica : METRICAS.entrySet()) {
                        Object v = r.get(metrica.getValue());
                        if (v instanceof Number n && !Double.isNaN(n.doubleValue())) {
                            valores.put(conjunto.getKey() + "_" + metrica.getKey(), n.doubleValue());
                        }
                    }
                }
                registrarLote(corrida, p, valores, Map.of("ganador", String.valueOf(cualquiera.getBoolean(4))));
                terminar(corrida);
            }
            System.out.printf("[kadi-ml] MLflow: %d corridas registradas en el experimento %s (%s)%n",
                    porModelo.size() + 1, EXPERIMENTO, url);
        } catch (IOException | RuntimeException e) {
            System.out.printf("[kadi-ml] MLflow no disponible en %s (%s); el entrenamiento no se registró%n", url, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Hiperparámetros fijados explícitamente en el clasificador del candidato. */
    private static Map<String, String> hiperparametros(String modelo) {
        Map<String, String> p = new LinkedHashMap<>();
        for (Candidato c : Candidato.todos()) {
            if (c.nombre().equals(modelo)) {
                PipelineStage clasificador = c.clasificador();
                for (Param<?> param : clasificador.params()) {
                    if (clasificador.isSet(param) && !param.name().endsWith("Col")) {
                        p.put(param.name(), String.valueOf(clasificador.getOrDefault(param)));
                    }
                }
            }
        }
        return p;
    }

    private String experimento() throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url
                        + "/api/2.0/mlflow/experiments/get-by-name?experiment_name="
                        + URLEncoder.encode(EXPERIMENTO, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 200) {
            return json.readTree(r.body()).path("experiment").path("experiment_id").asText();
        }
        ObjectNode cuerpo = json.createObjectNode().put("name", EXPERIMENTO);
        return post("/api/2.0/mlflow/experiments/create", cuerpo).path("experiment_id").asText();
    }

    private String crearCorrida(String experimento, String nombre, long inicio, String padre)
            throws IOException, InterruptedException {
        ObjectNode cuerpo = json.createObjectNode()
                .put("experiment_id", experimento)
                .put("run_name", nombre)
                .put("start_time", inicio);
        ArrayNode etiquetas = cuerpo.putArray("tags");
        etiquetas.addObject().put("key", "mlflow.source.name").put("value", "kadi-ml");
        if (padre != null) {
            etiquetas.addObject().put("key", "mlflow.parentRunId").put("value", padre);
        }
        return post("/api/2.0/mlflow/runs/create", cuerpo).path("run").path("info").path("run_id").asText();
    }

    private void registrarLote(String corrida, Map<String, String> parametros, Map<String, Double> metricas,
                               Map<String, String> etiquetas) throws IOException, InterruptedException {
        long ahora = System.currentTimeMillis();
        ObjectNode cuerpo = json.createObjectNode().put("run_id", corrida);
        ArrayNode p = cuerpo.putArray("params");
        parametros.forEach((k, v) -> p.addObject().put("key", k).put("value", v));
        ArrayNode m = cuerpo.putArray("metrics");
        metricas.forEach((k, v) -> m.addObject().put("key", k).put("value", v).put("timestamp", ahora).put("step", 0));
        ArrayNode t = cuerpo.putArray("tags");
        etiquetas.forEach((k, v) -> t.addObject().put("key", k).put("value", v));
        post("/api/2.0/mlflow/runs/log-batch", cuerpo);
    }

    private void terminar(String corrida) throws IOException, InterruptedException {
        post("/api/2.0/mlflow/runs/update", json.createObjectNode()
                .put("run_id", corrida).put("status", "FINISHED").put("end_time", System.currentTimeMillis()));
    }

    private JsonNode post(String ruta, ObjectNode cuerpo) throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url + ruta))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(cuerpo)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) {
            throw new IOException("MLflow respondió " + r.statusCode() + " en " + ruta + ": " + r.body());
        }
        return json.readTree(r.body());
    }
}
