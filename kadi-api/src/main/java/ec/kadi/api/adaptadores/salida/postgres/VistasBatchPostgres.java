package ec.kadi.api.adaptadores.salida.postgres;

import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.VectorSemana;
import ec.kadi.api.dominio.puertos.salida.VistasBatch;
import io.r2dbc.spi.Row;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lee de PostgreSQL/PostGIS las vistas que carga kadi-serving. */
@Component
public class VistasBatchPostgres implements VistasBatch {

    private static final String SEMANA = "anio, semana, idx, inicio, fin";

    private final DatabaseClient db;
    private final JsonMapper json;

    public VistasBatchPostgres(DatabaseClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Override
    public Mono<ModeloLineal> modeloLineal(String enfermedad, int horizonte) {
        return db.sql("SELECT definicion FROM modelo_lineal WHERE enfermedad = :e AND horizonte = :h")
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .map((row, meta) -> row.get("definicion", String.class))
                .one()
                .map(texto -> modeloLineal(enfermedad, horizonte, texto));
    }

    @Override
    public Mono<VectorSemana> variables(String enfermedad, String codProvincia, int anio, int semana) {
        return db.sql(CONSULTA_VARIABLES + " AND v.anio = :a AND v.semana = :s")
                .bind("e", enfermedad)
                .bind("c", codProvincia)
                .bind("a", anio)
                .bind("s", semana)
                .map((row, meta) -> vector(row))
                .one();
    }

    @Override
    public Mono<VectorSemana> ultimasVariables(String enfermedad, String codProvincia) {
        return db.sql(CONSULTA_VARIABLES + " ORDER BY v.anio DESC, v.semana DESC LIMIT 1")
                .bind("e", enfermedad)
                .bind("c", codProvincia)
                .map((row, meta) -> vector(row))
                .one();
    }

    private static final String CONSULTA_VARIABLES = """
            SELECT v.cod_provincia, p.nombre, v.region, v.anio, v.semana, v.valores
            FROM variables_semana v
            JOIN provincia p ON p.cod_provincia = v.cod_provincia
            WHERE v.enfermedad = :e AND v.cod_provincia = :c""";

    private VectorSemana vector(Row row) {
        Map<String, Double> valores = new HashMap<>();
        JsonNode nodo = json.readTree(row.get("valores", String.class));
        for (Map.Entry<String, JsonNode> e : nodo.properties()) {
            if (e.getValue().isNumber()) {
                valores.put(e.getKey(), e.getValue().asDouble());
            }
        }
        return new VectorSemana(row.get("cod_provincia", String.class), row.get("nombre", String.class),
                row.get("region", String.class), entero(row, "anio"), entero(row, "semana"), valores);
    }

    private ModeloLineal modeloLineal(String enfermedad, int horizonte, String texto) {
        JsonNode d = json.readTree(texto);
        List<ModeloLineal.Variable> variables = new ArrayList<>();
        for (JsonNode v : d.path("variables")) {
            variables.add(new ModeloLineal.Variable(v.path("nombre").asText(), v.path("coeficiente").asDouble(),
                    v.path("mediana").asDouble(), v.path("media").asDouble()));
        }
        Map<String, Double> regiones = new HashMap<>();
        for (JsonNode r : d.path("regiones")) {
            regiones.put(r.path("region").asText(), r.path("coeficiente").asDouble());
        }
        return new ModeloLineal(enfermedad, horizonte, d.path("umbral").asDouble(), d.path("intercepto").asDouble(),
                variables, regiones);
    }

    @Override
    public Mono<String> provinciasGeoJson() {
        return db.sql("""
                        SELECT json_build_object(
                            'type', 'FeatureCollection',
                            'features', COALESCE(json_agg(json_build_object(
                                'type', 'Feature',
                                'id', cod_provincia,
                                'geometry', geojson::json,
                                'properties', json_build_object(
                                    'cod_provincia', cod_provincia, 'provincia', nombre, 'region', region,
                                    'poblacion', poblacion, 'area_km2', area_km2,
                                    'densidad_hab_km2', densidad_hab_km2, 'lat', lat, 'lon', lon)
                            ) ORDER BY cod_provincia), '[]'::json)
                        )::text AS geojson
                        FROM provincia
                        """)
                .map((row, meta) -> row.get("geojson", String.class))
                .one();
    }

    @Override
    public Mono<Long> provincias() {
        return db.sql("SELECT count(*) AS n FROM provincia")
                .map((row, meta) -> row.get("n", Long.class))
                .one();
    }

    @Override
    public Flux<Semana> semanas(String enfermedad) {
        return db.sql("SELECT DISTINCT " + SEMANA + " FROM semana_provincia WHERE enfermedad = :e ORDER BY idx")
                .bind("e", enfermedad)
                .map((row, meta) -> semana(row))
                .all();
    }

    @Override
    public Mono<Semana> ultimaSemanaDatos() {
        return db.sql("SELECT " + SEMANA + " FROM semana_provincia WHERE casos IS NOT NULL ORDER BY idx DESC LIMIT 1")
                .map((row, meta) -> semana(row))
                .one();
    }

    @Override
    public Mono<Semana> ultimaSemanaPrediccion(String enfermedad, int horizonte) {
        return db.sql("""
                        SELECT p.anio, p.semana, p.idx, s.inicio, s.fin
                        FROM prediccion p
                        LEFT JOIN (SELECT DISTINCT anio, semana, inicio, fin FROM semana_provincia) s
                               ON s.anio = p.anio AND s.semana = p.semana
                        WHERE p.enfermedad = :e AND p.horizonte = :h
                        ORDER BY p.idx DESC
                        LIMIT 1
                        """)
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .map((row, meta) -> semana(row))
                .one();
    }

    @Override
    public Flux<RiesgoProvincia> riesgo(String enfermedad, int horizonte, int anio, int semana) {
        return db.sql("""
                        SELECT p.cod_provincia, pr.nombre, pr.region, p.anio, p.semana, p.horizonte,
                               p.probabilidad, p.nivel, p.ranking, p.brote_real,
                               s.casos, s.tasa_100k, s.umbral, s.lluvia_mm, s.agua_estancada_pct
                        FROM prediccion p
                        JOIN provincia pr ON pr.cod_provincia = p.cod_provincia
                        LEFT JOIN semana_provincia s
                               ON s.enfermedad = p.enfermedad AND s.cod_provincia = p.cod_provincia
                              AND s.anio = p.anio AND s.semana = p.semana
                        WHERE p.enfermedad = :e AND p.horizonte = :h AND p.anio = :a AND p.semana = :s
                        ORDER BY p.ranking
                        """)
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .bind("a", anio)
                .bind("s", semana)
                .map((row, meta) -> new RiesgoProvincia(
                        row.get("cod_provincia", String.class),
                        row.get("nombre", String.class),
                        row.get("region", String.class),
                        entero(row, "anio"),
                        entero(row, "semana"),
                        entero(row, "horizonte"),
                        row.get("probabilidad", Double.class),
                        row.get("nivel", String.class),
                        entero(row, "ranking"),
                        enteroDesdeDecimal(row, "brote_real"),
                        row.get("casos", Double.class),
                        row.get("tasa_100k", Double.class),
                        row.get("umbral", Double.class),
                        row.get("lluvia_mm", Double.class),
                        row.get("agua_estancada_pct", Double.class)))
                .all();
    }

    @Override
    public Flux<PuntoSerie> serieProvincia(String enfermedad, int horizonte, String codProvincia, int desde, int hasta) {
        return db.sql("""
                        SELECT s.anio, s.semana, s.inicio, s.casos, s.umbral, s.brote, s.lluvia_mm,
                               s.lluvia_anomalia, s.temp_media_c, s.humedad_media_pct, s.agua_estancada_pct,
                               p.probabilidad, p.nivel, s.estimada
                        FROM semana_provincia s
                        LEFT JOIN prediccion p
                               ON p.enfermedad = s.enfermedad AND p.cod_provincia = s.cod_provincia
                              AND p.anio = s.anio AND p.semana = s.semana AND p.horizonte = :h
                        WHERE s.enfermedad = :e AND s.cod_provincia = :c
                          AND s.anio * 100 + s.semana BETWEEN :d AND :hasta
                        ORDER BY s.idx
                        """)
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .bind("c", codProvincia)
                .bind("d", desde)
                .bind("hasta", hasta)
                .map((row, meta) -> new PuntoSerie(
                        entero(row, "anio"),
                        entero(row, "semana"),
                        row.get("inicio", LocalDate.class),
                        row.get("casos", Double.class),
                        row.get("umbral", Double.class),
                        row.get("brote", Integer.class),
                        null,
                        row.get("lluvia_mm", Double.class),
                        row.get("lluvia_anomalia", Double.class),
                        row.get("temp_media_c", Double.class),
                        row.get("humedad_media_pct", Double.class),
                        row.get("agua_estancada_pct", Double.class),
                        row.get("probabilidad", Double.class),
                        row.get("nivel", String.class),
                        row.get("estimada", Boolean.class)))
                .all();
    }

    @Override
    public Flux<PuntoSerie> serieNacional(String enfermedad, int desde, int hasta) {
        return db.sql("""
                        SELECT anio, semana, min(inicio) AS inicio,
                               sum(casos) AS casos, sum(umbral) AS umbral,
                               count(*) FILTER (WHERE brote = 1) AS provincias_en_brote,
                               round(avg(lluvia_mm)::numeric, 2)::float8 AS lluvia_mm,
                               round(avg(lluvia_anomalia)::numeric, 2)::float8 AS lluvia_anomalia,
                               round(avg(temp_media_c)::numeric, 2)::float8 AS temp_media_c,
                               round(avg(humedad_media_pct)::numeric, 2)::float8 AS humedad_media_pct,
                               round(avg(agua_estancada_pct)::numeric, 3)::float8 AS agua_estancada_pct,
                               bool_or(estimada) AS estimada
                        FROM semana_provincia
                        WHERE enfermedad = :e AND anio * 100 + semana BETWEEN :d AND :hasta
                        GROUP BY anio, semana, idx
                        ORDER BY idx
                        """)
                .bind("e", enfermedad)
                .bind("d", desde)
                .bind("hasta", hasta)
                .map((row, meta) -> new PuntoSerie(
                        entero(row, "anio"),
                        entero(row, "semana"),
                        row.get("inicio", LocalDate.class),
                        row.get("casos", Double.class),
                        row.get("umbral", Double.class),
                        null,
                        enteroDesdeLargo(row, "provincias_en_brote"),
                        row.get("lluvia_mm", Double.class),
                        row.get("lluvia_anomalia", Double.class),
                        row.get("temp_media_c", Double.class),
                        row.get("humedad_media_pct", Double.class),
                        row.get("agua_estancada_pct", Double.class),
                        null,
                        null,
                        row.get("estimada", Boolean.class)))
                .all();
    }

    @Override
    public Flux<Metrica> metricas(String enfermedad) {
        String filtro = enfermedad == null ? "" : " WHERE enfermedad = :e";
        DatabaseClient.GenericExecuteSpec consulta = db.sql(
                "SELECT * FROM metrica" + filtro + " ORDER BY enfermedad, horizonte, conjunto, ganador DESC, modelo");
        if (enfermedad != null) {
            consulta = consulta.bind("e", enfermedad);
        }
        return consulta.map((row, meta) -> new Metrica(
                        row.get("enfermedad", String.class),
                        entero(row, "horizonte"),
                        row.get("modelo", String.class),
                        row.get("conjunto", String.class),
                        Boolean.TRUE.equals(row.get("ganador", Boolean.class)),
                        row.get("umbral", Double.class),
                        row.get("recall", Double.class),
                        row.get("precision", Double.class),
                        row.get("f1", Double.class),
                        row.get("f2", Double.class),
                        row.get("auc_roc", Double.class),
                        row.get("auc_pr", Double.class),
                        row.get("vp", Long.class),
                        row.get("fp", Long.class),
                        row.get("fn", Long.class),
                        row.get("vn", Long.class),
                        row.get("tasa_alertas", Double.class),
                        row.get("episodios", Integer.class),
                        row.get("detectados", Integer.class),
                        row.get("anticipacion_semanas", Double.class),
                        row.get("configuracion", String.class),
                        row.get("precision_alto", Double.class)))
                .all();
    }

    @Override
    public Flux<ModeloElegido> modelos() {
        return db.sql("SELECT enfermedad, horizonte, modelo, umbral, importancias FROM modelo_elegido ORDER BY enfermedad, horizonte")
                .map((row, meta) -> new ModeloElegido(
                        row.get("enfermedad", String.class),
                        entero(row, "horizonte"),
                        row.get("modelo", String.class),
                        row.get("umbral", Double.class),
                        ModeloElegido.leerImportancias(row.get("importancias", String.class))))
                .all();
    }

    /** La misma medida que guarda kadi-ml en modelo_elegido, pero con todas las variables y no solo las 10 primeras. */
    @Override
    public Flux<ModeloElegido.Importancia> pesos(String enfermedad, int horizonte) {
        return db.sql("""
                        WITH desviacion AS (
                            SELECT x.key AS variable, stddev_samp(x.value::float8) AS sd
                            FROM variables_semana v, json_each_text(v.valores::json) x
                            WHERE v.enfermedad = :e
                            GROUP BY x.key
                        ), efecto AS (
                            SELECT c ->> 'nombre' AS variable, abs((c ->> 'coeficiente')::float8) * coalesce(sd, 0) AS valor
                            FROM modelo_lineal m, json_array_elements(m.definicion::json -> 'variables') c
                            JOIN desviacion d ON d.variable = c ->> 'nombre'
                            WHERE m.enfermedad = :e AND m.horizonte = :h
                        )
                        SELECT variable, valor / nullif(sum(valor) OVER (), 0) AS peso FROM efecto ORDER BY peso DESC
                        """)
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .map((row, meta) -> {
                    Double peso = row.get("peso", Double.class);
                    return new ModeloElegido.Importancia(row.get("variable", String.class), peso == null ? 0 : peso);
                })
                .all();
    }

    @Override
    public Flux<Curvas.Observacion> observaciones(String enfermedad, int horizonte) {
        return db.sql("""
                        SELECT anio, probabilidad, brote_real
                        FROM prediccion
                        WHERE enfermedad = :e AND horizonte = :h AND brote_real IS NOT NULL
                        """)
                .bind("e", enfermedad)
                .bind("h", horizonte)
                .map((row, meta) -> new Curvas.Observacion(
                        entero(row, "anio"),
                        row.get("probabilidad", Double.class),
                        row.get("brote_real", Double.class) >= 0.5))
                .all();
    }

    private static Semana semana(Row row) {
        return new Semana(entero(row, "anio"), entero(row, "semana"), entero(row, "idx"),
                row.get("inicio", LocalDate.class), row.get("fin", LocalDate.class));
    }

    private static int entero(Row row, String columna) {
        Integer valor = row.get(columna, Integer.class);
        return valor == null ? 0 : valor;
    }

    private static Integer enteroDesdeDecimal(Row row, String columna) {
        Double valor = row.get(columna, Double.class);
        return valor == null ? null : (int) Math.round(valor);
    }

    private static Integer enteroDesdeLargo(Row row, String columna) {
        Long valor = row.get(columna, Long.class);
        return valor == null ? null : valor.intValue();
    }
}
