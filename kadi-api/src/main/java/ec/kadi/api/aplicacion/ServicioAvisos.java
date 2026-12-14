package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.ChatNoDisponible;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.entrada.AvisarAlertas;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import ec.kadi.api.dominio.puertos.salida.Suscriptores;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Bot de avisos. Una provincia genera aviso solo cuando <em>sube</em> a riesgo alto o de bajo a
 * medio (no mientras sigue igual), para un solo horizonte, así el chat no se llena durante una
 * ola. El de riesgo alto lleva la explicación redactada; si no hay, un texto fijo con los mismos
 * datos. El de riesgo medio es un mensaje corto y sereno.
 *
 * <p>Comandos: {@code /riesgo} (las dos enfermedades), {@code /riesgo d} (dengue),
 * {@code /riesgo l} (leptospirosis), {@code /explica <provincia> [d|l]}, {@code /alertas},
 * {@code /suscribir}, {@code /cancelar} y {@code /ayuda}. Los avisos van al chat de vigilancia
 * (configuración) y a quienes se suscriban.
 *
 * <p>{@code /riesgo}, {@code /explica} y {@code /alertas} llevan las dos enfermedades a la misma semana de
 * pronóstico ({@link Sincronia}). Los avisos automáticos, en cambio, siguen siempre el mismo horizonte:
 * cada uno dice su semana, y cambiar de horizonte haría perder la comparación con el nivel anterior.
 */
public final class ServicioAvisos implements AvisarAlertas {

    private static final Logger LOG = Logger.getLogger(ServicioAvisos.class.getName());

    static final String AYUDA = """
            Hola, soy KADI. Aviso con unas semanas de anticipación en qué provincias del Ecuador es \
            probable un brote de dengue o de leptospirosis, para actuar antes de que suban los casos.

            Con /suscribir le aviso por mi cuenta cuando el riesgo suba en una provincia. También puede \
            preguntarme:
            /riesgo: las provincias con más riesgo de dengue y de leptospirosis
            /riesgo d: solo dengue
            /riesgo l: solo leptospirosis
            /riesgo Esmeraldas: el riesgo de esa provincia en las dos enfermedades
            /explica Guayas: por qué esa provincia tiene ese riesgo (agregue d o l para una sola enfermedad)
            /alertas: las provincias que están en riesgo alto y por qué
            /suscribir: recibir los avisos en este chat
            /cancelar: dejar de recibirlos
            /ayuda: este mensaje""";

    static final String SUSCRITO = "Listo. Desde ahora le aviso en este chat cuando el riesgo suba en una provincia. "
            + "Para dejar de recibir los avisos, escriba /cancelar.";
    static final String YA_SUSCRITO = "Este chat ya recibe los avisos. Para dejar de recibirlos, escriba /cancelar.";
    static final String CANCELADO = "Listo. Este chat ya no recibirá avisos. Puede seguir consultando cuando quiera "
            + "y volver con /suscribir.";
    static final String NO_SUSCRITO = "Este chat no estaba recibiendo avisos. Para recibirlos, escriba /suscribir.";
    static final String CHAT_VIGILANCIA = "Este es el chat principal de KADI y siempre recibe los avisos.";

    /** Texto que Telegram muestra al abrir el bot por primera vez (hasta 512 caracteres). */
    static final String DESCRIPCION = """
            KADI avisa con unas semanas de anticipación en qué provincias del Ecuador es probable un brote \
            de dengue o de leptospirosis. Cruza los casos del MSP con la lluvia, el clima y el agua estancada \
            detectada por satélite. Escriba /riesgo para ver la situación de esta semana.""";

    /** Frase corta del perfil del bot (hasta 120 caracteres). */
    static final String DESCRIPCION_CORTA = "Alerta temprana de brotes de dengue y leptospirosis en el Ecuador.";

    /** Menú de comandos que aparece al escribir "/". */
    static final Map<String, String> COMANDOS = comandos();

    private static final Map<String, String> ICONOS = Map.of("alto", "🔴", "medio", "🟠", "bajo", "🟢");
    private static final Map<String, String> LETRAS = Map.of("d", "dengue", "l", "leptospirosis");
    private static final int PROVINCIAS_POR_ENFERMEDAD = 5;
    private static final int ALERTAS_A_REVISAR = 500;
    /** Alertas con su explicación por enfermedad; las demás van solo con el nombre, para no pasar del largo de un mensaje. */
    /** Provincias de cada enfermedad que /alertas explica con su párrafo; las demás van nombradas (un mensaje cabe en 4096 caracteres). */
    private static final int ALERTAS_EXPLICADAS = 3;

    private final SeguirAlertas alertas;
    private final ConsultarVigilancia consultas;
    private final ExplicarRiesgo explicaciones;
    private final RedactarExplicacion redaccion;
    private final Mensajeria mensajeria;
    private final Suscriptores suscriptores;
    private final String chatAvisos;
    private final int horizonte;
    private final Duration pausa;
    private final Map<String, String> niveles = new ConcurrentHashMap<>();

    public ServicioAvisos(SeguirAlertas alertas, ConsultarVigilancia consultas, ExplicarRiesgo explicaciones,
                          RedactarExplicacion redaccion, Mensajeria mensajeria, Suscriptores suscriptores,
                          String chatAvisos, int horizonte, Duration pausa) {
        this.alertas = alertas;
        this.consultas = consultas;
        this.explicaciones = explicaciones;
        this.redaccion = redaccion;
        this.mensajeria = mensajeria;
        this.suscriptores = suscriptores;
        this.chatAvisos = chatAvisos;
        this.horizonte = horizonte;
        this.pausa = pausa;
    }

    private static Map<String, String> comandos() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("riesgo", "Provincias con más riesgo, o el de una provincia: /riesgo Esmeraldas (d: dengue, l: lepto)");
        m.put("explica", "Por qué una provincia tiene ese riesgo, por ejemplo /explica Guayas");
        m.put("alertas", "Provincias en riesgo alto y por qué");
        m.put("suscribir", "Recibir los avisos en este chat");
        m.put("cancelar", "Dejar de recibir los avisos");
        m.put("ayuda", "Qué puede hacer KADI");
        return m;
    }

    @Override
    public Mono<Void> presentarse() {
        return mensajeria.presentar(COMANDOS, DESCRIPCION, DESCRIPCION_CORTA)
                .onErrorResume(e -> {
                    LOG.warning("No se pudo configurar el perfil del bot: " + e.getClass().getSimpleName());
                    return Mono.empty();
                });
    }

    @Override
    public Flux<Void> avisos() {
        return alertas.enVivo()
                .filter(a -> a.horizonteSemanas() == horizonte)
                .filter(this::sube)
                .concatMap(a -> mensajeAlerta(a)
                        .flatMap(this::difundir)
                        .doOnNext(n -> LOG.info("Aviso de riesgo " + a.nivel() + " enviado a " + n + " chats: " + a.enfermedad()
                                + " en " + a.provincia() + ", semana " + a.semanaEpi() + " de " + a.anio()))
                        .then()
                        .onErrorResume(e -> {
                            LOG.warning("No se pudo enviar el aviso de " + a.provincia() + ": " + e.getClass().getSimpleName());
                            return Mono.empty();
                        })
                        .then(Mono.delay(pausa))
                        .then());
    }

    /** Envía el texto al chat de vigilancia y a los suscriptores; dice a cuántos llegó. */
    private Mono<Long> difundir(String texto) {
        Flux<String> principal = chatAvisos == null || chatAvisos.isBlank() ? Flux.empty() : Flux.just(chatAvisos);
        Flux<String> suscritos = suscriptores.todos().onErrorResume(e -> {
            LOG.warning("No se pudo leer la lista de suscriptores: " + e.getClass().getSimpleName());
            return Flux.empty();
        });
        return Flux.concat(principal, suscritos).distinct()
                .concatMap(chat -> mensajeria.enviar(chat, texto).thenReturn(chat)
                        // que un chat falle no deja sin aviso a los demás; quien bloqueó el bot sale de la lista
                        .onErrorResume(ChatNoDisponible.class, e -> suscriptores.quitar(chat).then(Mono.empty()))
                        .onErrorResume(e -> {
                            LOG.warning("No se pudo enviar un aviso: " + e.getClass().getSimpleName());
                            return Mono.empty();
                        }))
                .count();
    }

    private Mono<String> suscribir(String chat) {
        return chat.equals(chatAvisos) ? Mono.just(CHAT_VIGILANCIA)
                : suscriptores.agregar(chat).map(nuevo -> nuevo ? SUSCRITO : YA_SUSCRITO);
    }

    private Mono<String> cancelar(String chat) {
        return chat.equals(chatAvisos) ? Mono.just(CHAT_VIGILANCIA)
                : suscriptores.quitar(chat).map(estaba -> estaba ? CANCELADO : NO_SUSCRITO);
    }

    @Override
    public Flux<Void> conversacion() {
        return mensajeria.recibir()
                .concatMap(m -> responder(m.chat(), m.texto())
                        .flatMap(texto -> mensajeria.enviar(m.chat(), texto))
                        .onErrorResume(e -> {
                            LOG.warning("No se pudo responder un comando: " + e.getClass().getSimpleName());
                            return Mono.empty();
                        }));
    }

    /**
     * Recuerda el último nivel de cada provincia y dice si acaba de subir a medio o a alto. La primera
     * alerta de cada provincia solo sirve de referencia: sin ella, al arrancar el streaming
     * llegaría un aviso por cada provincia que ya estaba en alto.
     */
    boolean sube(Alerta a) {
        String anterior = niveles.put(a.enfermedad() + "|" + a.codProv() + "|" + a.horizonteSemanas(), a.nivel());
        return anterior != null && ("alto".equals(a.nivel()) && !"alto".equals(anterior)
                || "medio".equals(a.nivel()) && "bajo".equals(anterior));
    }

    /** Título de cada provincia en todos los mensajes: «🔴 Dengue en Guayas: riesgo alto». */
    static String titulo(String enfermedad, String provincia, String nivel) {
        return ICONOS.getOrDefault(nivel, "") + " " + mayuscula(enfermedad) + " en " + provincia + ": riesgo " + nivel;
    }

    /**
     * El párrafo que explica el riesgo de una provincia: el que redacta el modelo de lenguaje (verificado cifra
     * por cifra y guardado, el mismo de la app y de /explica); si no lo hay, un texto fijo con los mismos datos.
     */
    private Mono<String> parrafo(String enfermedad, int h, String cod, int anio, int semana, String sinRedaccion) {
        return redaccion.redactar(enfermedad, h, cod, anio, semana)
                .map(r -> r.texto())
                .onErrorResume(e -> Mono.just(sinRedaccion))
                .defaultIfEmpty(sinRedaccion);
    }

    /**
     * Mensaje del aviso, igual en riesgo medio y alto, y el mismo de /explica y de la app: el título y el
     * párrafo que redacta el modelo de lenguaje. Sin redacción, un texto fijo con los mismos datos.
     */
    Mono<String> mensajeAlerta(Alerta a) {
        LocalDate inicio = Semana.inicioDe(a.anio(), a.semanaEpi());
        String casos = a.casosSemana() == null ? ""
                : " Casos notificados " + TextoExplicacion.rango(inicio) + ": " + TextoExplicacion.cifra(a.casosSemana()) + ".";
        String sinRedaccion = "Riesgo " + a.nivel() + " de brote para la semana "
                + TextoExplicacion.rango(inicio.plusWeeks(a.horizonteSemanas())) + " (probabilidad "
                + TextoExplicacion.porcentaje(a.probabilidad()) + ")." + casos + " Conviene "
                + TextoExplicacion.prevencion(a.enfermedad(), a.nivel()) + ".";
        return parrafo(a.enfermedad(), a.horizonteSemanas(), a.codProv(), a.anio(), a.semanaEpi(), sinRedaccion)
                .map(texto -> titulo(a.enfermedad(), a.provincia(), a.nivel()) + "\n" + texto);
    }

    Mono<String> responder(String chat, String texto) {
        List<String> partes = new ArrayList<>(Arrays.asList(texto == null ? new String[0] : texto.strip().split("\\s+")));
        if (partes.isEmpty() || partes.get(0).isBlank()) {
            return Mono.just(AYUDA);
        }
        String comando = partes.remove(0).toLowerCase(Locale.ROOT).replaceAll("@.*$", "");
        // la enfermedad se pide con una letra al final: d (dengue) o l (leptospirosis)
        List<String> enfermedades = Enfermedades.TODAS;
        if (!partes.isEmpty() && LETRAS.containsKey(partes.get(partes.size() - 1).toLowerCase(Locale.ROOT))) {
            enfermedades = List.of(LETRAS.get(partes.remove(partes.size() - 1).toLowerCase(Locale.ROOT)));
        }
        return switch (comando) {
            case "/riesgo" -> {
                String resto = String.join(" ", partes);
                List<String> nombradas = ServicioAnalista.enfermedadesEn(resto);
                // "/riesgo dengue" o "/riesgo lepto": la enfermedad escrita completa
                if (!nombradas.isEmpty() && resto.strip().split("\\s+").length == 1) {
                    yield riesgo(nombradas);
                }
                yield partes.isEmpty() ? riesgo(enfermedades) : riesgoDeProvincia(resto, enfermedades);
            }
            case "/alertas" -> alertasAltas();
            case "/explica" -> explica(String.join(" ", partes), enfermedades);
            case "/suscribir" -> suscribir(chat);
            case "/cancelar" -> cancelar(chat);
            case "/start", "/ayuda", "/help" -> Mono.just(AYUDA);
            default -> Mono.just("No entendí ese mensaje. Esto es lo que puedo hacer:\n\n" + AYUDA);
        };
    }

    private Mono<String> riesgo(List<String> enfermedades) {
        return Sincronia.horizontes(consultas, horizonte).flatMap(hs -> Flux.fromIterable(enfermedades)
                .concatMap(e -> consultas.riesgo(e, hs.get(e), null, null).take(PROVINCIAS_POR_ENFERMEDAD).collectList()
                        .map(lista -> seccionRiesgo(e, hs.get(e), lista)))
                .collectList())
                .map(secciones -> String.join("\n\n", secciones)
                        + "\n\nPara saber por qué: /explica y el nombre de la provincia.");
    }

    /** /riesgo Esmeraldas: el riesgo de esa provincia en las dos enfermedades, a 2, 3 y 4 semanas. */
    private Mono<String> riesgoDeProvincia(String provincia, List<String> enfermedades) {
        return Sincronia.horizontes(consultas, horizonte).flatMap(hs -> Flux.fromIterable(enfermedades)
                .concatMap(e -> buscarProvincia(e, hs.get(e), provincia).flatMap(r -> Flux.fromIterable(Enfermedades.HORIZONTES)
                        .concatMap(x -> consultas.riesgo(e, x, null, null)
                                .filter(p -> p.codProvincia().equals(r.codProvincia())).next()
                                .map(p -> "a " + x + " semanas " + TextoExplicacion.porcentaje(p.probabilidad()) + " (" + p.nivel() + ")"))
                        .collectList()
                        .map(lista -> titulo(e, r.provincia(), r.nivel()) + " para la semana "
                                + TextoExplicacion.rango(Semana.inicioDe(r.anio(), r.semana()).plusWeeks(hs.get(e)))
                                + "\nRiesgo de brote " + String.join(", ", lista) + ".")))
                .collectList()
                .map(textos -> textos.isEmpty()
                        ? "No encontré la provincia \"" + provincia + "\". Revise cómo está escrita, por ejemplo: /riesgo Los Ríos"
                        : String.join("\n\n", textos) + "\n\nPara saber por qué: /explica " + provincia));
    }

    /** La provincia por su nombre, su código, su ciudad principal o abreviada (sto, sta). */
    private Mono<RiesgoProvincia> buscarProvincia(String enfermedad, int h, String texto) {
        String buscada = ServicioAnalista.nombreDeProvincia(texto);
        return consultas.riesgo(enfermedad, h, null, null)
                .filter(r -> r.codProvincia().equals(texto.strip()) || normalizar(r.provincia()).contains(buscada)
                        || (!buscada.isBlank() && buscada.contains(normalizar(r.provincia()))))
                .next();
    }

    private String seccionRiesgo(String enfermedad, int h, List<RiesgoProvincia> lista) {
        String nombre = mayuscula(enfermedad);
        if (lista.isEmpty()) {
            return nombre + ": todavía no hay pronóstico.";
        }
        RiesgoProvincia primera = lista.get(0);
        LocalDate inicio = Semana.inicioDe(primera.anio(), primera.semana());
        StringBuilder sb = new StringBuilder(nombre).append(": riesgo de brote para la semana ")
                .append(TextoExplicacion.rango(inicio.plusWeeks(h))).append('\n');
        for (RiesgoProvincia r : lista) {
            sb.append('\n').append(ICONOS.getOrDefault(r.nivel(), "")).append(' ').append(r.provincia())
                    .append(": riesgo ").append(r.nivel()).append(", ").append(TextoExplicacion.porcentaje(r.probabilidad()));
        }
        return sb.toString();
    }

    /**
     * Provincias que, según la última alerta del streaming de cada una, están en riesgo alto, cada una con
     * su porcentaje, la semana del pronóstico y las dos razones que más pesan. Usa el mismo horizonte que
     * {@code /riesgo}, para que las dos enfermedades hablen de la misma semana.
     */
    private Mono<String> alertasAltas() {
        return Sincronia.horizontes(consultas, horizonte).flatMap(hs -> alertas.recientes(null, null, ALERTAS_A_REVISAR)
                .filter(a -> a.horizonteSemanas() == hs.getOrDefault(a.enfermedad(), horizonte))
                .collectList())
                .flatMap(lista -> {
                    // la alerta más reciente de cada provincia y enfermedad, solo si sigue en alto
                    Map<String, Alerta> ultima = new LinkedHashMap<>();
                    lista.forEach(a -> ultima.putIfAbsent(a.enfermedad() + "|" + a.codProv(), a));
                    List<Alerta> altas = ultima.values().stream().filter(a -> "alto".equals(a.nivel()))
                            .sorted((x, y) -> Double.compare(y.probabilidad(), x.probabilidad())).toList();
                    if (altas.isEmpty()) {
                        return Mono.just("Ninguna provincia está en riesgo alto.");
                    }
                    return Flux.fromIterable(Enfermedades.TODAS)
                            .concatMap(enf -> seccionAlertas(enf, altas.stream().filter(a -> enf.equals(a.enfermedad())).toList()))
                            .collectList()
                            .map(lineas -> "Provincias en riesgo alto:\n\n"
                                    + String.join("\n\n", lineas));
                });
    }

    private Flux<String> seccionAlertas(String enfermedad, List<Alerta> altas) {
        Flux<String> explicadas = Flux.fromIterable(altas).take(ALERTAS_EXPLICADAS).concatMap(this::lineaAlerta);
        if (altas.size() <= ALERTAS_EXPLICADAS) {
            return explicadas;
        }
        return explicadas.concatWithValues("🔴 También en riesgo alto de " + enfermedad + ": " + String.join(", ",
                altas.stream().skip(ALERTAS_EXPLICADAS).map(Alerta::provincia).toList()) + ".");
    }

    private Mono<String> lineaAlerta(Alerta a) {
        return mensajeAlerta(a);
    }

    private Mono<String> explica(String provincia, List<String> enfermedades) {
        if (provincia.isBlank()) {
            return Mono.just("Dígame la provincia, por ejemplo: /explica Guayas (o /explica Guayas d para solo dengue)");
        }
        return Sincronia.horizontes(consultas, horizonte).flatMap(hs -> Flux.fromIterable(enfermedades)
                .concatMap(e -> buscarProvincia(e, hs.get(e), provincia)
                        .flatMap(r -> Mono.zip(
                                redaccion.redactar(e, hs.get(e), r.codProvincia(), r.anio(), r.semana()).map(t -> t.texto()),
                                masDatos(e, hs.get(e), r))
                                .map(t -> titulo(e, r.provincia(), r.nivel()) + "\n" + t.getT1() + t.getT2())))
                .collectList())
                .map(textos -> textos.isEmpty()
                        ? "No encontré la provincia \"" + provincia + "\". Revise cómo está escrita, por ejemplo: /explica Los Ríos"
                        : String.join("\n\n", textos));
    }

    /**
     * Lo que /explica suma al párrafo del aviso, sacado de los datos (sin modelo de lenguaje): el riesgo a 2, 3
     * y 4 semanas, el cambio frente a la semana anterior, los casos de las últimas semanas y el clima frente a lo normal.
     */
    private Mono<String> masDatos(String enf, int h, RiesgoProvincia r) {
        Mono<List<String>> horizontes = Flux.fromIterable(Enfermedades.HORIZONTES)
                .concatMap(x -> consultas.riesgo(enf, x, null, null).filter(p -> p.codProvincia().equals(r.codProvincia())).next()
                        .map(p -> "a " + x + " semanas " + TextoExplicacion.porcentaje(p.probabilidad()) + " (" + p.nivel() + ")"))
                .collectList();
        Mono<List<PuntoSerie>> serie = consultas.serie(enf, h, r.codProvincia(), null, null).collectList();
        return Mono.zip(horizontes, serie).map(t -> {
            StringBuilder sb = new StringBuilder("\n\nMás datos:\n");
            if (!t.getT1().isEmpty()) {
                sb.append("• Riesgo de brote ").append(String.join(", ", t.getT1())).append(".\n");
            }
            List<PuntoSerie> puntos = t.getT2();
            if (puntos.size() >= 2) {
                PuntoSerie ahora = puntos.get(puntos.size() - 1);
                PuntoSerie antes = puntos.get(puntos.size() - 2);
                if (ahora.probabilidad() != null && antes.probabilidad() != null) {
                    double cambio = (ahora.probabilidad() - antes.probabilidad()) * 100;
                    sb.append("• Frente a la semana anterior: ").append(Math.abs(cambio) < 0.5 ? "casi igual, "
                                    : cambio > 0 ? "subió de " : "bajó de ")
                            .append(Math.abs(cambio) < 0.5 ? "" : TextoExplicacion.porcentaje(antes.probabilidad()) + " a ")
                            .append(TextoExplicacion.porcentaje(ahora.probabilidad())).append(".\n");
                }
                List<String> casos = puntos.subList(Math.max(0, puntos.size() - 4), puntos.size()).stream()
                        .map(p -> p.casos() == null ? "sin dato" : TextoExplicacion.cifra(p.casos())).toList();
                sb.append("• Casos de las últimas ").append(casos.size()).append(" semanas: ").append(String.join(", ", casos));
                if (ahora.umbral() != null) {
                    sb.append(" (umbral de brote de la última: ").append(TextoExplicacion.cifra(ahora.umbral())).append(')');
                }
                sb.append(".\n");
            }
            sb.append(ServicioAnalista.climaFrenteALoNormal(puntos, true));
            return sb.toString().stripTrailing();
        }).onErrorResume(e -> Mono.just("")).defaultIfEmpty("");
    }

    private static String mayuscula(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }
}
