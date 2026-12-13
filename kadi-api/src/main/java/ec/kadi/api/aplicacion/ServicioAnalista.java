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
import ec.kadi.api.dominio.chat.ContextoChat;
import ec.kadi.api.dominio.chat.Herramienta;
import ec.kadi.api.dominio.chat.LlamadaHerramienta;
import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.ConversarAnalista;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Chat analista: el modelo de lenguaje local responde preguntas sobre KADI consultando las
 * mismas vistas que el dashboard mediante herramientas de solo lectura (function calling).
 *
 * <p>La enfermedad no la decide el modelo: sale de la pregunta (aunque esté mal escrita), de las
 * preguntas anteriores o de la que está elegida en el dashboard; si no hay ninguna pista, las
 * herramientas traen las dos. Cada cifra de la respuesta se compara con los resultados de la misma
 * enfermedad; si alguna no aparece, si generaliza por zonas, si dice que se esperan casos o si
 * respondió sin consultar, se le pide reescribir una vez y, si insiste, la respuesta sale marcada
 * como no verificada.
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
            herramientas; no respondas de memoria ni copies cifras de tus respuestas anteriores: en cada \
            pregunta nueva, consulta otra vez.
            - Toda cifra que escribas debe venir de los resultados de las herramientas. No inventes cifras, \
            fechas ni causas.
            - Di siempre de qué enfermedad es cada cifra. Si los resultados traen dengue y leptospirosis, \
            responde de las dos por separado y no mezcles sus cifras.
            - Para preguntas sobre una provincia (su riesgo, a 2, 3 o 4 semanas, sus casos recientes o por qué) \
            usa ficha_provincia.
            - Los casos de los resultados son los notificados en la semana de los datos. KADI no pronostica \
            cuántos casos habrá: pronostica la probabilidad de que haya un brote.
            - Hay casos semanales por provincia desde 2020 hasta la última semana publicada por el MSP. Antes \
            de decir que no hay un dato, consulta una herramienta; solo si ella no lo trae, dilo.
            - Para totales de un año o comparar años usa casos_por_anio; para semanas recientes, serie_casos.
            - No hables de zonas (norte, sur) ni generalices ("todas", "la mayoría"): nombra las provincias una por una.
            - El pronóstico es a 2, 3 o 4 semanas: di siempre para qué semana es (la que trae la herramienta), nunca "la próxima semana".
            - Si te preguntan algo ajeno a KADI, al dengue o a la leptospirosis en el Ecuador, explica que \
            solo puedes ayudar con eso.
            - Texto plano, sin tablas ni markdown; puedes usar guiones para listas.
            - No muestres detalles internos del modelo (umbral de alerta, coeficientes, nombres técnicos de variables) salvo que te los pregunten; explica con palabras simples.
            - Si no te dicen el horizonte, no lo pongas: el sistema elige el que lleva las dos enfermedades a la \
            misma semana de pronóstico.""";

    static final String REESCRIBIR = "Tu respuesta tiene cifras que no aparecen en los resultados de las herramientas. "
            + "Reescríbela usando solo cifras que estén en esos resultados.";

    static final String REESCRIBIR_GENERAL = "Tu respuesta generaliza sobre grupos de provincias (zonas, todas o la mayoría) o "
            + "habla de la próxima semana, y los datos no dicen eso. Reescríbela nombrando solo provincias concretas con su "
            + "nivel y diciendo a cuántas semanas es el pronóstico.";

    static final String REESCRIBIR_ENFERMEDAD = "Tu respuesta usa cifras de una enfermedad para hablar de la otra. "
            + "Reescríbela usando, para cada enfermedad, solo los resultados de esa enfermedad, y di de cuál es cada cifra.";

    static final String REESCRIBIR_CASOS = "Dijiste que se esperan o se pronostican casos. Los casos de los resultados son "
            + "los notificados en la semana de los datos: KADI no pronostica cuántos casos habrá, solo la probabilidad de "
            + "brote. Reescribe la respuesta sin decir eso.";

    static final String CONSULTAR = "No consultaste ninguna herramienta. Consulta la que corresponda y responde solo con "
            + "sus resultados; no copies cifras de respuestas anteriores.";

    /** Generalizaciones o plazos que los datos no respaldan y que revisar las cifras no detecta. */
    private static final Pattern GENERALIZA = Pattern.compile(
            "\\b(norte|sur|oriente|occidente|la mayoria|tod[oa]s? (?:las|el|los)|ninguna (?:otra )?provincia|proxima semana)\\b");

    /** "Se esperan 113 casos": los casos son notificados, no un pronóstico. */
    private static final Pattern CASOS_FUTUROS = Pattern.compile(
            "\\b(?:pronostic|esper|preve|prevista|habra|tendra)\\w*\\s+(?:unos\\s+|aproximadamente\\s+|alrededor de\\s+)?\\d[\\d.,]*\\s+casos");

    /** Leptospirosis aunque esté mal escrita (lepto, liptospirosis, leptopirosis) o se diga zoonosis. */
    private static final Pattern LEPTOSPIROSIS = Pattern.compile("\\b(?:l[eiy]pto\\w*|zoonos\\w*)");
    private static final Pattern DENGUE = Pattern.compile("\\bdeng\\w*");
    private static final Pattern DIGITO = Pattern.compile("\\d");

    static final String SIN_RESPUESTA = "No pude responder esa pregunta con los datos de KADI.";

    private static final Set<String> ROLES = Set.of("user", "assistant");

    /** Herramientas que piden una provincia: si el modelo no la da, se usa la elegida en el dashboard. */
    private static final Set<String> CON_PROVINCIA = Set.of("ficha_provincia", "explicar_riesgo", "simular_escenario");

    static final List<Herramienta> HERRAMIENTAS = List.of(
            new Herramienta("ficha_provincia",
                    "Ficha de UNA provincia: su riesgo de brote a 2, 3 y 4 semanas (probabilidad y nivel), los casos "
                            + "notificados en la última semana y lo que más sube el riesgo. Úsala para cualquier "
                            + "pregunta sobre una provincia.",
                    objeto(Map.of("provincia", texto("Nombre o código INEC de la provincia"), "enfermedad", enfermedad()),
                            "provincia")),
            new Herramienta("riesgo_provincias",
                    "Riesgo de brote de las 24 provincias en una semana, ordenadas de mayor a menor probabilidad, "
                            + "agrupadas por nivel y con los casos notificados. Sin año y semana, la última semana con datos.",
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
                    "Casos notificados semana a semana en las últimas semanas, del país o de una provincia, con el "
                            + "canal endémico (umbral de brote), la lluvia y si la semana estuvo en brote.",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Provincia (opcional; sin ella, el país)"),
                            "semanas", entero("Cuántas semanas hacia atrás (por defecto 12, máximo 52)")), "enfermedad")),
            new Herramienta("casos_por_anio",
                    "Total de casos de cada año desde 2020 hasta el año en curso, del país o de una provincia, con "
                            + "cuántas semanas estuvo en brote. Úsala para totales anuales y comparaciones entre años.",
                    objeto(Map.of("enfermedad", enfermedad(), "provincia", texto("Provincia (opcional; sin ella, el país)")),
                            "enfermedad")),
            new Herramienta("metricas_modelo",
                    "Qué tan bueno es el modelo: cuántos brotes detecta, cuántos avisos aciertan y cuántos son "
                            + "falsas alarmas, en la prueba fuera de muestra de 2025 y 2026, por horizonte.",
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

    /**
     * Enfermedades de la pregunta. {@code explicita}: la pregunta (o una anterior, o el dashboard) las nombró;
     * si no, son las dos porque no hubo ninguna pista.
     */
    record Objetivo(List<String> enfermedades, boolean explicita) {

        static final Objetivo LAS_DOS = new Objetivo(Enfermedades.TODAS, false);

        boolean una() {
            return enfermedades.size() == 1;
        }

        /** Enfermedades que se consultan para una llamada: el modelo no puede cambiar la de la pregunta. */
        List<String> para(Map<String, Object> argumentos) {
            if (una()) {
                return enfermedades;
            }
            String pedida = enfermedadPedida(argumentos);
            return explicita && pedida != null ? List.of(pedida) : enfermedades;
        }
    }

    /** Resultado de una herramienta para una enfermedad ({@code null}: no es de ninguna en particular). */
    record Resultado(String enfermedad, String texto) {
    }

    /** Lo que se va juntando en una respuesta: qué datos salieron de cada enfermedad y qué herramientas se usaron. */
    private static final class Turno {
        final Objetivo objetivo;
        final String provincia;
        final StringBuilder general = new StringBuilder();
        final Map<String, StringBuilder> porEnfermedad = new LinkedHashMap<>();
        final List<String> usadas = new ArrayList<>();

        Turno(Objetivo objetivo, String provincia) {
            this.objetivo = objetivo;
            this.provincia = provincia;
        }

        void anotar(Resultado r) {
            (r.enfermedad() == null ? general : porEnfermedad.computeIfAbsent(r.enfermedad(), k -> new StringBuilder()))
                    .append(r.texto()).append('\n');
        }

        String todos() {
            StringBuilder sb = new StringBuilder(general);
            porEnfermedad.values().forEach(sb::append);
            return sb.toString();
        }

        /** Datos con los que puede hablar una respuesta: los de las enfermedades que nombra (o las de la pregunta). */
        String de(String respuesta) {
            List<String> nombradas = enfermedadesEn(respuesta);
            StringBuilder sb = new StringBuilder(general);
            for (String e : nombradas.isEmpty() ? objetivo.enfermedades() : nombradas) {
                sb.append(porEnfermedad.getOrDefault(e, new StringBuilder()));
            }
            return sb.toString();
        }
    }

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
    public Mono<RespuestaAnalista> responder(List<MensajeChat> historial, ContextoChat contexto) {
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
        ContextoChat ctx = contexto == null ? ContextoChat.NINGUNO : contexto;
        List<MensajeChat> recientes = historial.subList(Math.max(0, historial.size() - MENSAJES_MAXIMOS), historial.size());
        Turno t = new Turno(objetivo(recientes, ctx.enfermedad()), ctx.provincia());
        return nombreProvincia(ctx.provincia()).map(nombre -> {
            List<MensajeChat> mensajes = new ArrayList<>();
            mensajes.add(MensajeChat.sistema(SISTEMA + "\n" + nota(t.objetivo, nombre)));
            for (MensajeChat m : recientes) {
                mensajes.add(new MensajeChat(m.rol(), m.contenido(), List.of(), null));
                if ("user".equals(m.rol())) {
                    t.general.append(m.contenido()).append('\n');
                }
            }
            return mensajes;
        }).flatMap(mensajes -> turno(mensajes, t, 0, false));
    }

    /**
     * Enfermedad de la pregunta: la que nombra el último mensaje del usuario; si no nombra ninguna, la de sus
     * mensajes anteriores (una pregunta de seguimiento como "¿y en Guayas?"); si tampoco, la elegida en el
     * dashboard; si no hay ninguna pista, las dos.
     */
    static Objetivo objetivo(List<MensajeChat> historial, String delTablero) {
        for (int i = historial.size() - 1; i >= 0; i--) {
            MensajeChat m = historial.get(i);
            if ("user".equals(m.rol())) {
                List<String> nombradas = enfermedadesEn(m.contenido());
                if (!nombradas.isEmpty()) {
                    return new Objetivo(nombradas, true);
                }
            }
        }
        return delTablero != null ? new Objetivo(List.of(delTablero), true) : Objetivo.LAS_DOS;
    }

    /** Enfermedades que nombra un texto, sin importar tildes, mayúsculas ni errores comunes de escritura. */
    static List<String> enfermedadesEn(String texto) {
        String t = texto == null ? "" : ServicioAvisos.normalizar(texto);
        List<String> nombradas = new ArrayList<>();
        if (DENGUE.matcher(t).find()) {
            nombradas.add("dengue");
        }
        if (LEPTOSPIROSIS.matcher(t).find()) {
            nombradas.add("leptospirosis");
        }
        return nombradas;
    }

    /** Lo que el modelo debe saber de esta pregunta en particular. */
    private static String nota(Objetivo o, String provincia) {
        String enfermedad = o.una()
                ? "Esta pregunta es sobre " + o.enfermedades().get(0) + ": responde solo de " + o.enfermedades().get(0) + "."
                : o.explicita() ? "Esta pregunta es sobre dengue y leptospirosis."
                : "La pregunta no dice la enfermedad: responde de dengue y de leptospirosis, cada una por separado.";
        return provincia.isEmpty() ? enfermedad
                : enfermedad + " En el dashboard está elegida la provincia " + provincia
                        + ": si la pregunta habla de una sola provincia sin nombrarla, es esa.";
    }

    private Mono<String> nombreProvincia(String codigo) {
        if (codigo == null) {
            return Mono.just("");
        }
        return consultas.riesgo(Enfermedades.TODAS.get(0), horizonte, null, null)
                .filter(r -> r.codProvincia().equals(codigo)).next()
                .map(RiesgoProvincia::provincia)
                .onErrorResume(e -> Mono.empty())
                .defaultIfEmpty("");
    }

    private Mono<RespuestaAnalista> turno(List<MensajeChat> mensajes, Turno t, int ronda, boolean reintento) {
        return modelo.conversar(mensajes, HERRAMIENTAS).flatMap(m -> {
            if (!m.llamadas().isEmpty() && ronda < RONDAS_MAXIMAS) {
                mensajes.add(m);
                return Flux.fromIterable(m.llamadas())
                        .concatMap(llamada -> ejecutar(llamada, t.objetivo, t.provincia)
                                .onErrorResume(e -> Mono.just(List.of(new Resultado(null, "Error: " + e.getMessage()))))
                                .doOnNext(resultados -> {
                                    t.usadas.add(llamada.nombre());
                                    resultados.forEach(t::anotar);
                                    mensajes.add(MensajeChat.resultado(llamada.nombre(), unir(resultados)));
                                }))
                        .then(Mono.defer(() -> turno(mensajes, t, ronda + 1, reintento)));
            }
            String texto = TextoExplicacion.limpiar(m.contenido());
            if (texto.isBlank()) {
                return Mono.just(new RespuestaAnalista(SIN_RESPUESTA, t.usadas, true, modelo.nombre()));
            }
            String correccion = revisar(texto, t);
            if (correccion != null && !reintento) {
                mensajes.add(MensajeChat.asistente(texto));
                mensajes.add(MensajeChat.usuario(correccion));
                return turno(mensajes, t, ronda, true);
            }
            return Mono.just(new RespuestaAnalista(texto, t.usadas, correccion == null, modelo.nombre()));
        });
    }

    /** Qué hay que corregir de la respuesta ({@code null} si nada). */
    private static String revisar(String texto, Turno t) {
        String normal = ServicioAvisos.normalizar(texto);
        if (t.usadas.isEmpty() && DIGITO.matcher(texto).find() && !TextoExplicacion.soloCifrasDe(texto, t.general.toString())) {
            return CONSULTAR;
        }
        if (CASOS_FUTUROS.matcher(normal).find()) {
            return REESCRIBIR_CASOS;
        }
        if (generaliza(normal, t.todos())) {
            return REESCRIBIR_GENERAL;
        }
        if (!TextoExplicacion.soloCifrasDe(texto, t.todos())) {
            return REESCRIBIR;
        }
        if (!TextoExplicacion.soloCifrasDe(texto, t.de(texto))) {
            return REESCRIBIR_ENFERMEDAD;
        }
        return null;
    }

    /**
     * Si la respuesta generaliza. "Ninguna provincia" se acepta cuando los datos traen un nivel vacío
     * (por ejemplo, ninguna en riesgo alto de leptospirosis).
     */
    static boolean generaliza(String normal, String datos) {
        java.util.regex.Matcher m = GENERALIZA.matcher(normal);
        while (m.find()) {
            if (!("ninguna provincia".equals(m.group()) && datos.contains("): ninguna."))) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- herramientas

    /** Ejecuta una herramienta con la enfermedad que pide el modelo, o con las dos si no pide ninguna válida. */
    Mono<String> ejecutar(LlamadaHerramienta llamada) {
        String pedida = enfermedadPedida(llamada.argumentos());
        Objetivo objetivo = pedida == null ? Objetivo.LAS_DOS : new Objetivo(List.of(pedida), true);
        return ejecutar(llamada, objetivo, null).map(ServicioAnalista::unir);
    }

    Mono<List<Resultado>> ejecutar(LlamadaHerramienta llamada, Objetivo objetivo, String provinciaTablero) {
        String nombre = llamada.nombre();
        Map<String, Object> a = new HashMap<>(llamada.argumentos());
        if (CON_PROVINCIA.contains(nombre) && provinciaTablero != null && (texto(a, "provincia") == null
                || texto(a, "provincia").isBlank())) {
            a.put("provincia", provinciaTablero);
        }
        if ("alertas_recientes".equals(nombre) && !objetivo.una()) {
            // las alertas de las dos enfermedades ya van juntas y cada línea dice la suya
            return ultimasAlertas(null, limite(a)).map(texto -> List.of(new Resultado(null, texto)));
        }
        List<String> enfermedades = objetivo.para(a);
        return Flux.fromIterable(enfermedades)
                .concatMap(enf -> {
                    Mono<Resultado> r = horizonte(nombre, a, enf)
                            .flatMap(h -> ejecutar(nombre, a, enf, h))
                            .map(texto -> new Resultado(enf, texto));
                    // con las dos enfermedades, que falle una no deja sin respuesta a la otra
                    return enfermedades.size() == 1 ? r
                            : r.onErrorResume(e -> Mono.just(new Resultado(enf, mayuscula(enf) + ": " + e.getMessage())));
                })
                .collectList();
    }

    private static String unir(List<Resultado> resultados) {
        return resultados.stream().map(Resultado::texto).collect(Collectors.joining("\n\n"));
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
            case "ficha_provincia" -> provincia(enf, texto(a, "provincia")).flatMap(cod -> ficha(enf, cod));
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
            case "alertas_recientes" -> ultimasAlertas(enf, limite(a));
            default -> Mono.error(new IllegalArgumentException("Herramienta desconocida: " + nombre));
        };
    }

    /** Lo de la tarjeta «Riesgo según la anticipación» del dashboard, más los casos notificados y el porqué. */
    private Mono<String> ficha(String enf, String cod) {
        Mono<List<Map.Entry<Integer, RiesgoProvincia>>> porHorizonte = Flux.fromIterable(Enfermedades.HORIZONTES)
                .concatMap(h -> consultas.riesgo(enf, h, null, null).filter(r -> r.codProvincia().equals(cod)).next()
                        .map(r -> (Map.Entry<Integer, RiesgoProvincia>) new AbstractMap.SimpleEntry<>(h, r)))
                .collectList();
        return Mono.zip(porHorizonte, Sincronia.horizontes(consultas, horizonte)).flatMap(t -> {
            List<Map.Entry<Integer, RiesgoProvincia>> lista = t.getT1();
            if (lista.isEmpty()) {
                return Mono.just("No hay pronóstico de " + enf + " para esa provincia.");
            }
            RiesgoProvincia base = lista.get(0).getValue();
            Mono<String> motivos = explicaciones == null ? Mono.just("")
                    : explicaciones.explicar(enf, t.getT2().getOrDefault(enf, horizonte), cod, null, null)
                    .map(e -> TextoExplicacion.motivos(e, 2))
                    .onErrorResume(e -> Mono.just(""))
                    .defaultIfEmpty("");
            return motivos.map(porque -> {
                StringBuilder sb = new StringBuilder(mayuscula(enf)).append(" en ").append(base.provincia())
                        .append(", con datos hasta la semana ").append(base.semana()).append(" de ").append(base.anio())
                        .append(" (").append(TextoExplicacion.rango(Semana.inicioDe(base.anio(), base.semana()))).append("):\n");
                if (base.casos() != null) {
                    sb.append("- Casos de ").append(enf).append(" notificados en la semana ").append(base.semana()).append(" de ")
                            .append(base.anio()).append(": ").append(TextoExplicacion.cifra(base.casos()));
                    if (base.umbral() != null) {
                        sb.append(" (umbral de brote para esa semana: ").append(TextoExplicacion.cifra(base.umbral())).append(')');
                    }
                    sb.append(".\n");
                }
                for (Map.Entry<Integer, RiesgoProvincia> e : lista) {
                    RiesgoProvincia r = e.getValue();
                    sb.append("- Pronóstico de ").append(enf).append(" a ").append(e.getKey()).append(" semanas, para la semana ")
                            .append(TextoExplicacion.rango(Semana.inicioDe(r.anio(), r.semana()).plusWeeks(e.getKey())))
                            .append(": probabilidad de brote ").append(TextoExplicacion.porcentaje(r.probabilidad()))
                            .append(", riesgo ").append(r.nivel()).append(", puesto ").append(r.ranking())
                            .append(" entre las provincias.\n");
                }
                if (!porque.isEmpty()) {
                    sb.append("- Lo que más sube el riesgo de ").append(enf).append(": ").append(porque).append(".\n");
                }
                sb.append("KADI pronostica la probabilidad de brote, no cuántos casos habrá.");
                return sb.toString();
            });
        });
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
                    sb.append(", casos notificados en la semana ").append(p.semana()).append(": ")
                            .append(TextoExplicacion.cifra(p.casos()));
                }
                sb.append('\n');
            }
            sb.append("Los porcentajes son la probabilidad de brote; los casos son los ya notificados, no un pronóstico.");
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
                        StringBuilder sb = new StringBuilder("Casos de " + enf + " notificados por semana en "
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
                    sb.append("El año con más casos de ").append(enf).append(" fue ").append(orden.get(0))
                            .append(". De más a menos: ").append(String.join(", ", orden)).append(".\n");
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
                    StringBuilder sb = new StringBuilder("Modelo de " + enf + " en la prueba fuera de muestra (2025 y 2026), "
                            + "contando como aviso el riesgo medio o alto:\n");
                    for (Metrica m : lista) {
                        sb.append("- ").append(mayuscula(enf)).append(" a ").append(m.horizonte()).append(" semanas (")
                                .append(m.modelo().replace('_', ' ')).append("): detecta el ").append(porcentaje(m.recall()))
                                .append(" de las semanas con brote (recall); de sus avisos, acierta el ")
                                .append(porcentaje(m.precision())).append(" (precisión)");
                        if (m.precision() != null) {
                            sb.append(" y el ").append(TextoExplicacion.porcentaje(1 - m.precision())).append(" son falsas alarmas");
                        }
                        sb.append("; avisa en el ").append(porcentaje(m.tasaAlertas())).append(" de las semanas; AUC PR ")
                                .append(decimal(m.aucPr())).append(" (de 0 a 1, más alto es mejor).\n");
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
        return "Simulación de " + s.observado().enfermedad() + " en la provincia " + s.observado().provincia()
                + ", datos de la semana " + s.observado().semana() + " de "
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

    /** La enfermedad que pidió el modelo, si es una de las dos ({@code null} si no pidió o no existe). */
    private static String enfermedadPedida(Map<String, Object> a) {
        String e = texto(a, "enfermedad");
        if (e == null) {
            return null;
        }
        List<String> nombradas = enfermedadesEn(e);
        return nombradas.size() == 1 ? nombradas.get(0) : null;
    }

    private static int limite(Map<String, Object> a) {
        return Math.min(30, Math.max(1, entero(a, "limite", 10)));
    }

    private static String mayuscula(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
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
