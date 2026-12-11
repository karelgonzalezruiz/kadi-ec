package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.Simulacion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.chat.Herramienta;
import ec.kadi.api.dominio.chat.LlamadaHerramienta;
import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.ConversarAnalista;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Chat analista: el modelo de lenguaje local responde preguntas sobre KADI consultando las
 * mismas vistas que el dashboard mediante herramientas de solo lectura (function calling).
 * Cada cifra de la respuesta se compara con los resultados de las herramientas y con la
 * pregunta; si alguna no aparece o generaliza por zonas, se le pide reescribir una vez y, si insiste, la respuesta
 * sale marcada como no verificada.
 */
public final class ServicioAnalista implements ConversarAnalista {

    static final int RONDAS_MAXIMAS = 4;
    static final int MENSAJES_MAXIMOS = 12;
    static final int LARGO_MAXIMO = 1000;

    static final String SISTEMA = """
            Eres el analista de datos de KADI, el sistema de alerta temprana de dengue y leptospirosis \
            del Ecuador. Respondes en español, breve y claro (hasta 5 frases o una lista corta), a técnicos \
            de salud pública.
            Reglas:
            - Para cualquier dato (riesgo, casos, explicaciones, métricas, alertas o escenarios) usa las \
            herramientas; no respondas de memoria.
            - Toda cifra que escribas debe venir de los resultados de las herramientas. No inventes cifras, \
            fechas ni causas.
            - Hay casos semanales por provincia desde 2020 hasta la última semana publicada por el MSP. Antes \
            de decir que no hay un dato, consulta una herramienta; solo si ella no lo trae, dilo.
            - Para totales de un año o comparar años usa casos_por_anio; para semanas recientes, serie_casos.
            - No hables de zonas (norte, sur) ni generalices ("todas", "la mayoría"): nombra las provincias una por una.
            - El pronóstico es a 2, 3 o 4 semanas: di siempre para qué semana es (la que trae la herramienta), nunca "la próxima semana".
            - Si te preguntan algo ajeno a KADI, al dengue o a la leptospirosis en el Ecuador, explica que \
            solo puedes ayudar con eso.
            - Texto plano, sin tablas ni markdown; puedes usar guiones para listas.
            - No muestres detalles internos del modelo (umbral de alerta, coeficientes, nombres técnicos de variables) salvo que te los pregunten; explica con palabras simples.
            - Si no te dicen la enfermedad, usa dengue. Si no te dicen el horizonte, no lo pongas: el sistema elige \
            el que lleva las dos enfermedades a la misma semana de pronóstico.""";

    static final String REESCRIBIR = "Tu respuesta tiene cifras que no aparecen en los resultados de las herramientas. "
            + "Reescríbela usando solo cifras que estén en esos resultados.";

    static final String REESCRIBIR_GENERAL = "Tu respuesta generaliza sobre grupos de provincias (zonas, todas o la mayoría) o "
            + "habla de la próxima semana, y los datos no dicen eso. Reescríbela nombrando solo provincias concretas con su "
            + "nivel y diciendo a cuántas semanas es el pronóstico.";

    /** Generalizaciones o plazos que los datos no respaldan y que revisar las cifras no detecta. */
    private static final Pattern GENERALIZA = Pattern.compile(
            "\\b(norte|sur|oriente|occidente|la mayoria|tod[oa]s? (?:las|el|los)|ninguna (?:otra )?provincia|proxima semana)\\b");

    static final String SIN_RESPUESTA = "No pude responder esa pregunta con los datos de KADI.";

    private static final Set<String> ROLES = Set.of("user", "assistant");

    static final List<Herramienta> HERRAMIENTAS = List.of(
            new Herramienta("riesgo_provincias",
                    "Riesgo de brote de las 24 provincias en una semana, ordenadas de mayor a menor probabilidad, "
                            + "con casos y tasa de esa semana. Sin año y semana, la última semana con datos.",
                    objeto(Map.of("enfermedad", enfermedad(), "horizonte", horizonte(),
                            "anio", entero("Año (opcional)"), "semana", entero("Semana epidemiológica (opcional)")),
                            "enfermedad")),
            new Herramienta("explicar_riesgo",
                    "Por qué una provincia tiene su nivel de riesgo: probabilidad, umbral y los factores que más "
                            + "lo suben o bajan (lluvia, casos, agua estancada, etc.).",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Nombre o código INEC de la provincia"),
                            "horizonte", horizonte(), "anio", entero("Año (opcional)"),
                            "semana", entero("Semana epidemiológica (opcional)")), "enfermedad", "provincia")),
            new Herramienta("serie_casos",
                    "Casos semanales de las últimas semanas, del país o de una provincia, con el canal endémico "
                            + "(umbral de brote), la lluvia y si la semana estuvo en brote.",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Provincia (opcional; sin ella, el país)"),
                            "semanas", entero("Cuántas semanas hacia atrás (por defecto 12, máximo 52)")), "enfermedad")),
            new Herramienta("casos_por_anio",
                    "Total de casos de cada año desde 2020 hasta el año en curso, del país o de una provincia, con "
                            + "cuántas semanas estuvo en brote. Úsala para totales anuales y comparaciones entre años.",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Provincia (opcional; sin ella, el país)")),
                            "enfermedad")),
            new Herramienta("metricas_modelo",
                    "Qué tan bueno es el modelo: AUC PR, recall, precisión y semanas con aviso en la "
                            + "prueba fuera de muestra de 2025 y 2026, por horizonte.",
                    objeto(Map.of("enfermedad", enfermedad()), "enfermedad")),
            new Herramienta("simular_escenario",
                    "Simulador: cómo cambiaría el riesgo de una provincia si la lluvia se multiplica, cambia el agua "
                            + "estancada o la temperatura o la humedad.",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Nombre o código INEC de la provincia"),
                            "horizonte", horizonte(),
                            "factor_lluvia", numero("Multiplica la lluvia (1 = igual, 2 = el doble, 0,5 = la mitad)"),
                            "agua_pct", numero("Agua estancada en % del área (opcional)"),
                            "delta_temperatura", numero("Grados que se suman a la temperatura (opcional)"),
                            "delta_humedad", numero("Puntos que se suman a la humedad (opcional)")),
                            "enfermedad", "provincia")),
            new Herramienta("alertas_recientes",
                    "Últimas alertas que llegaron en tiempo real desde el streaming (Kafka y Spark).",
                    objeto(Map.of("enfermedad", enfermedad(), "limite", entero("Cuántas (por defecto 10, máximo 30)")))));

    private final ModeloLenguaje modelo;
    private final ConsultarVigilancia consultas;
    private final ExplicarRiesgo explicaciones;
    private final SeguirAlertas alertas;
    private final int horizonte;

    public ServicioAnalista(ModeloLenguaje modelo, ConsultarVigilancia consultas, ExplicarRiesgo explicaciones,
                            SeguirAlertas alertas, int horizonte) {
        this.modelo = modelo;
        this.consultas = consultas;
        this.explicaciones = explicaciones;
        this.alertas = alertas;
        this.horizonte = horizonte;
    }

    @Override
    public Mono<RespuestaAnalista> responder(List<MensajeChat> historial) {
        if (historial == null || historial.isEmpty() || !"user".equals(historial.get(historial.size() - 1).rol())) {
            return Mono.error(new IllegalArgumentException("La conversación debe terminar con un mensaje del usuario"));
        }
        for (MensajeChat m : historial) {
            if (!ROLES.contains(m.rol()) || m.contenido() == null || m.contenido().isBlank()
                    || m.contenido().length() > LARGO_MAXIMO) {
                return Mono.error(new IllegalArgumentException(
                        "Cada mensaje debe ser del usuario o del asistente y tener entre 1 y " + LARGO_MAXIMO + " caracteres"));
            }
        }
        List<MensajeChat> mensajes = new ArrayList<>();
        mensajes.add(MensajeChat.sistema(SISTEMA));
        StringBuilder datos = new StringBuilder();
        for (MensajeChat m : historial.subList(Math.max(0, historial.size() - MENSAJES_MAXIMOS), historial.size())) {
            mensajes.add(new MensajeChat(m.rol(), m.contenido(), List.of(), null));
            if ("user".equals(m.rol())) {
                datos.append(m.contenido()).append('\n');
            }
        }
        return turno(mensajes, datos, new ArrayList<>(), 0, false);
    }

    private Mono<RespuestaAnalista> turno(List<MensajeChat> mensajes, StringBuilder datos, List<String> usadas,
                                         int ronda, boolean reintento) {
        return modelo.conversar(mensajes, HERRAMIENTAS).flatMap(m -> {
            if (!m.llamadas().isEmpty() && ronda < RONDAS_MAXIMAS) {
                mensajes.add(m);
                return Flux.fromIterable(m.llamadas())
                        .concatMap(llamada -> ejecutar(llamada)
                                .onErrorResume(e -> Mono.just("Error: " + e.getMessage()))
                                .doOnNext(resultado -> {
                                    usadas.add(llamada.nombre());
                                    datos.append(resultado).append('\n');
                                    mensajes.add(MensajeChat.resultado(llamada.nombre(), resultado));
                                }))
                        .then(Mono.defer(() -> turno(mensajes, datos, usadas, ronda + 1, reintento)));
            }
            String texto = TextoExplicacion.limpiar(m.contenido());
            if (texto.isBlank()) {
                return Mono.just(new RespuestaAnalista(SIN_RESPUESTA, usadas, true, modelo.nombre()));
            }
            boolean generaliza = GENERALIZA.matcher(ServicioAvisos.normalizar(texto)).find();
            boolean verificada = TextoExplicacion.soloCifrasDe(texto, datos.toString()) && !generaliza;
            if (!verificada && !reintento) {
                mensajes.add(MensajeChat.asistente(texto));
                mensajes.add(MensajeChat.usuario(generaliza ? REESCRIBIR_GENERAL : REESCRIBIR));
                return turno(mensajes, datos, usadas, ronda, true);
            }
            return Mono.just(new RespuestaAnalista(texto, usadas, verificada, modelo.nombre()));
        });
    }

    // ---------------------------------------------------------------- herramientas

    Mono<String> ejecutar(LlamadaHerramienta llamada) {
        Map<String, Object> a = llamada.argumentos();
        String enf = enfermedad(a);
        return horizonte(llamada.nombre(), a, enf).flatMap(h -> ejecutar(llamada.nombre(), a, enf, h));
    }

    /**
     * Horizonte de la consulta: el que se pidió o, si no se pidió ni se pidió una semana, el que lleva las
     * dos enfermedades a la misma semana de pronóstico (como el bot y el boletín).
     */
    private Mono<Integer> horizonte(String herramienta, Map<String, Object> a, String enf) {
        boolean usaPronostico = Set.of("riesgo_provincias", "explicar_riesgo", "simular_escenario").contains(herramienta);
        if (!usaPronostico || a.get("horizonte") != null || a.get("anio") != null || a.get("semana") != null) {
            return Mono.just(entero(a, "horizonte", horizonte));
        }
        return Sincronia.horizontes(consultas, horizonte).map(hs -> hs.getOrDefault(enf, horizonte));
    }

    private Mono<String> ejecutar(String nombre, Map<String, Object> a, String enf, int h) {
        return switch (nombre) {
            case "riesgo_provincias" -> riesgo(enf, h, entero(a, "anio", null), entero(a, "semana", null));
            case "explicar_riesgo" -> provincia(enf, texto(a, "provincia"))
                    .flatMap(cod -> explicaciones.explicar(enf, h, cod, entero(a, "anio", null), entero(a, "semana", null)))
                    .map(TextoExplicacion::hechos);
            case "serie_casos" -> serie(enf, texto(a, "provincia"), Math.min(52, Math.max(1, entero(a, "semanas", 12))));
            case "casos_por_anio" -> porAnio(enf, texto(a, "provincia"));
            case "metricas_modelo" -> metricas(enf);
            case "simular_escenario" -> provincia(enf, texto(a, "provincia"))
                    .flatMap(cod -> explicaciones.simular(enf, h, cod, null, null, new ModeloLineal.Escenario(
                            decimal(a, "factor_lluvia", 1.0), decimalONulo(a, "agua_pct"),
                            decimal(a, "delta_temperatura", 0.0), decimal(a, "delta_humedad", 0.0))))
                    .map(ServicioAnalista::simulacion);
            case "alertas_recientes" -> ultimasAlertas(a.containsKey("enfermedad") ? enf : null,
                    Math.min(30, Math.max(1, entero(a, "limite", 10))));
            default -> Mono.error(new IllegalArgumentException("Herramienta desconocida: " + nombre));
        };
    }

    private Mono<String> riesgo(String enf, int h, Integer anio, Integer semana) {
        return consultas.riesgo(enf, h, anio, semana).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "No hay predicciones de " + enf + " para esa semana.";
            }
            RiesgoProvincia p0 = lista.get(0);
            StringBuilder sb = new StringBuilder("Riesgo de brote de " + enf + " a " + h + " semanas, para la semana "
                    + TextoExplicacion.rango(Semana.inicioDe(p0.anio(), p0.semana()).plusWeeks(h)) + ", con datos de la semana "
                    + p0.semana() + " de " + p0.anio() + ":\n");
            // el modelo de lenguaje agrupa mal las provincias: se le da el resumen por nivel ya hecho
            for (String nivel : List.of("alto", "medio", "bajo")) {
                List<String> enNivel = lista.stream().filter(p -> nivel.equals(p.nivel())).map(RiesgoProvincia::provincia).toList();
                sb.append("En riesgo ").append(nivel).append(" (").append(enNivel.size()).append("): ")
                        .append(enNivel.isEmpty() ? "ninguna" : String.join(", ", enNivel)).append(".\n");
            }
            for (RiesgoProvincia p : lista) {
                sb.append(p.ranking()).append(". ").append(p.provincia()).append(": riesgo ").append(p.nivel()).append(", ")
                        .append(TextoExplicacion.porcentaje(p.probabilidad()));
                if (p.casos() != null) {
                    sb.append(", ").append(TextoExplicacion.cifra(p.casos())).append(" casos esa semana");
                }
                sb.append('\n');
            }
            return sb.toString().strip();
        });
    }

    private Mono<String> serie(String enf, String provincia, int semanas) {
        Mono<String> codigo = provincia == null || provincia.isBlank() ? Mono.just("") : provincia(enf, provincia);
        return Mono.zip(codigo, consultas.semanas(enf).collectList()).flatMap(t -> {
            List<Semana> lista = t.getT2();
            if (lista.isEmpty()) {
                return Mono.just("No hay semanas con datos de " + enf + ".");
            }
            Semana desde = lista.get(Math.max(0, lista.size() - semanas));
            String cod = t.getT1().isEmpty() ? null : t.getT1();
            return consultas.serie(enf, horizonte, cod, Semana.clave(desde.anio(), desde.semana()), null).collectList()
                    .map(puntos -> {
                        StringBuilder sb = new StringBuilder("Casos semanales de " + enf + " en "
                                + (cod == null ? "el país" : provincia) + ":\n");
                        for (PuntoSerie p : puntos) {
                            sb.append(p.anio()).append(" semana ").append(p.semana()).append(": ")
                                    .append(p.casos() == null ? "sin dato" : TextoExplicacion.cifra(p.casos()) + " casos");
                            if (p.umbral() != null) {
                                sb.append(", canal endémico ").append(TextoExplicacion.cifra(p.umbral()));
                            }
                            if (p.lluviaMm() != null) {
                                sb.append(", lluvia ").append(TextoExplicacion.cifra(p.lluviaMm())).append(" mm");
                            }
                            if (p.brote() != null && p.brote() == 1) {
                                sb.append(", en brote");
                            }
                            if (cod == null && p.provinciasEnBrote() != null) {
                                sb.append(", ").append(p.provinciasEnBrote()).append(" provincias en brote");
                            }
                            sb.append('\n');
                        }
                        return sb.toString().strip();
                    });
        });
    }

    private Mono<String> porAnio(String enf, String provincia) {
        boolean pais = provincia == null || provincia.isBlank();
        Mono<String> codigo = pais ? Mono.just("") : provincia(enf, provincia);
        return codigo.flatMap(cod -> consultas.serie(enf, horizonte, pais ? null : cod, null, null).collectList())
                .map(puntos -> {
                    Map<Integer, double[]> anios = new java.util.TreeMap<>();
                    for (PuntoSerie p : puntos) {
                        if (p.casos() == null) {
                            continue;
                        }
                        double[] a = anios.computeIfAbsent(p.anio(), k -> new double[3]);
                        a[0] += p.casos();
                        a[1] += p.brote() != null && p.brote() == 1 ? 1 : 0;
                        a[2] = p.semana();
                    }
                    if (anios.isEmpty()) {
                        return "No hay casos de " + enf + " registrados.";
                    }
                    int ultimo = ((java.util.TreeMap<Integer, double[]>) anios).lastKey();
                    StringBuilder sb = new StringBuilder("Casos de " + enf + " por año en "
                            + (pais ? "el país" : provincia) + ":\n");
                    // el modelo de lenguaje no siempre ordena bien las cifras: se le dan ya ordenadas
                    List<String> orden = anios.entrySet().stream()
                            .sorted((x, y) -> Double.compare(y.getValue()[0], x.getValue()[0]))
                            .map(x -> x.getKey() + " con " + Math.round(x.getValue()[0]) + " casos").toList();
                    sb.append("El año con más casos fue ").append(orden.get(0)).append(". De más a menos: ")
                            .append(String.join(", ", orden)).append(".\n");
                    anios.forEach((anio, a) -> {
                        sb.append(anio).append(": ").append(Math.round(a[0])).append(" casos");
                        if (!pais) {
                            sb.append(", ").append((int) a[1]).append(" semanas en brote");
                        }
                        if (anio == ultimo) {
                            sb.append(" (hasta la semana ").append((int) a[2]).append(')');
                        }
                        sb.append('\n');
                    });
                    return sb.toString().strip();
                });
    }

    private Mono<String> metricas(String enf) {
        return consultas.metricas(enf)
                .filter(m -> m.ganador() && "prueba".equals(m.conjunto()))
                .collectList()
                .map(lista -> {
                    if (lista.isEmpty()) {
                        return "No hay métricas del modelo de " + enf + ".";
                    }
                    StringBuilder sb = new StringBuilder("Modelo de " + enf + " en la prueba fuera de muestra (2025 y 2026):\n");
                    for (Metrica m : lista) {
                        sb.append("Horizonte ").append(m.horizonte()).append(" semanas, ").append(m.modelo().replace('_', ' '))
                                .append(": AUC PR ").append(decimal(m.aucPr())).append(", recall ").append(porcentaje(m.recall()))
                                .append(", precisión ").append(porcentaje(m.precision())).append(", alerta en ")
                                .append(porcentaje(m.tasaAlertas())).append(" de las semanas");
                        sb.append('\n');
                    }
                    return sb.toString().strip();
                });
    }

    private Mono<String> ultimasAlertas(String enf, int limite) {
        return alertas.recientes(enf, null, limite).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "No hay alertas registradas todavía.";
            }
            StringBuilder sb = new StringBuilder("Últimas alertas del streaming:\n");
            for (Alerta a : lista) {
                sb.append("- ").append(a.provincia()).append(", ").append(a.enfermedad()).append(" a ")
                        .append(a.horizonteSemanas()).append(" semanas: riesgo ").append(a.nivel()).append(", ")
                        .append(TextoExplicacion.porcentaje(a.probabilidad())).append(", semana ").append(a.semanaEpi())
                        .append(" de ").append(a.anio()).append('\n');
            }
            return sb.toString().strip();
        });
    }

    private static String simulacion(Simulacion s) {
        return "Provincia " + s.observado().provincia() + ", datos de la semana " + s.observado().semana() + " de "
                + s.observado().anio() + ", pronóstico a " + s.observado().horizonte() + " semanas.\n"
                + "Probabilidad observada: " + TextoExplicacion.porcentaje(s.observado().probabilidad())
                + " (riesgo " + s.observado().nivel() + ").\n"
                + "Con el escenario (lluvia por " + TextoExplicacion.cifra(s.escenario().factorLluvia())
                + (s.escenario().aguaPct() == null ? "" : ", agua estancada " + TextoExplicacion.cifra(s.escenario().aguaPct()) + " %")
                + (s.escenario().deltaTemperatura() == 0 ? "" : ", temperatura "
                + TextoExplicacion.cifra(s.escenario().deltaTemperatura()) + " °C")
                + (s.escenario().deltaHumedad() == 0 ? "" : ", humedad " + TextoExplicacion.cifra(s.escenario().deltaHumedad()) + " puntos")
                + "): " + TextoExplicacion.porcentaje(s.simulado().probabilidad()) + " (riesgo " + s.simulado().nivel() + ").\n"
                + "Cambio: " + TextoExplicacion.cifra(s.cambioPuntos()) + " puntos porcentuales.";
    }

    /** Código INEC de la provincia a partir del código o de su nombre (sin tildes ni mayúsculas). */
    private Mono<String> provincia(String enf, String texto) {
        if (texto == null || texto.isBlank()) {
            return Mono.error(new IllegalArgumentException("Falta la provincia"));
        }
        String buscada = ServicioAvisos.normalizar(texto);
        return consultas.riesgo(enf, horizonte, null, null)
                .filter(r -> r.codProvincia().equals(texto.strip()) || ServicioAvisos.normalizar(r.provincia()).contains(buscada)
                        || buscada.contains(ServicioAvisos.normalizar(r.provincia())))
                .next()
                .map(RiesgoProvincia::codProvincia)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("No conozco la provincia " + texto)));
    }

    // ---------------------------------------------------------------- argumentos

    private static String enfermedad(Map<String, Object> a) {
        String e = texto(a, "enfermedad");
        return e != null && Enfermedades.esValida(e.toLowerCase()) ? e.toLowerCase() : "dengue";
    }

    private static String texto(Map<String, Object> a, String clave) {
        Object v = a.get(clave);
        return v == null ? null : v.toString();
    }

    private static Integer entero(Map<String, Object> a, String clave, Integer porDefecto) {
        Object v = a.get(clave);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return (int) Double.parseDouble(s.replace(',', '.'));
            } catch (NumberFormatException e) {
                return porDefecto;
            }
        }
        return porDefecto;
    }

    private static double decimal(Map<String, Object> a, String clave, double porDefecto) {
        Double d = decimalONulo(a, clave);
        return d == null ? porDefecto : d;
    }

    private static Double decimalONulo(Map<String, Object> a, String clave) {
        Object v = a.get(clave);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s.replace(',', '.').replace("%", "").strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String decimal(Double d) {
        return d == null ? "sin dato" : String.format(java.util.Locale.forLanguageTag("es-EC"), "%.3f", d);
    }

    private static String porcentaje(Double d) {
        return d == null ? "sin dato" : TextoExplicacion.porcentaje(d);
    }

    // ---------------------------------------------------------------- JSON Schema de los parámetros

    private static Map<String, Object> objeto(Map<String, Object> propiedades, String... requeridos) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("type", "object");
        o.put("properties", propiedades);
        o.put("required", List.of(requeridos));
        return o;
    }

    private static Map<String, Object> enfermedad() {
        return Map.of("type", "string", "enum", Enfermedades.TODAS, "description", "Enfermedad");
    }

    private static Map<String, Object> horizonte() {
        return Map.of("type", "integer", "enum", Enfermedades.HORIZONTES,
                "description", "Semanas de anticipación, solo si el usuario las pide");
    }

    private static Map<String, Object> entero(String descripcion) {
        return Map.of("type", "integer", "description", descripcion);
    }

    private static Map<String, Object> numero(String descripcion) {
        return Map.of("type", "number", "description", descripcion);
    }

    private static Map<String, Object> texto(String descripcion) {
        return Map.of("type", "string", "description", descripcion);
    }
}
