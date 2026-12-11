package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.puertos.entrada.AvisarAlertas;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Bot de avisos. Una provincia genera aviso solo cuando <em>pasa</em> a riesgo alto (no mientras
 * sigue en alto), para un solo horizonte, así el chat no se llena durante una ola. Cada aviso
 * lleva la explicación redactada; si no hay explicación, sale sin ella.
 */
public final class ServicioAvisos implements AvisarAlertas {

    private static final Logger LOG = Logger.getLogger(ServicioAvisos.class.getName());

    static final String AYUDA = """
            Hola, soy KADI. Aviso con unas semanas de anticipación en qué provincias del Ecuador es \
            probable un brote de dengue o de leptospirosis, para actuar antes de que suban los casos.

            Escribo por mi cuenta cuando una provincia pasa a riesgo alto. También puede preguntarme:
            /riesgo: las 5 provincias con más riesgo de dengue
            /riesgo leptospirosis: lo mismo para leptospirosis
            /explica Guayas: por qué esa provincia tiene ese riesgo
            /alertas: las últimas alertas recibidas
            /ayuda: este mensaje""";

    private static final Map<String, String> ICONOS = Map.of("alto", "🔴", "medio", "🟠", "bajo", "🟢");

    private final SeguirAlertas alertas;
    private final ConsultarVigilancia consultas;
    private final RedactarExplicacion redaccion;
    private final Mensajeria mensajeria;
    private final String chatAvisos;
    private final int horizonte;
    private final Duration pausa;
    private final Map<String, String> niveles = new ConcurrentHashMap<>();

    public ServicioAvisos(SeguirAlertas alertas, ConsultarVigilancia consultas, RedactarExplicacion redaccion,
                          Mensajeria mensajeria, String chatAvisos, int horizonte, Duration pausa) {
        this.alertas = alertas;
        this.consultas = consultas;
        this.redaccion = redaccion;
        this.mensajeria = mensajeria;
        this.chatAvisos = chatAvisos;
        this.horizonte = horizonte;
        this.pausa = pausa;
    }

    @Override
    public Flux<Void> avisos() {
        return alertas.enVivo()
                .filter(a -> a.horizonteSemanas() == horizonte)
                .filter(this::subeAAlto)
                .concatMap(a -> mensajeAlerta(a)
                        .flatMap(texto -> mensajeria.enviar(chatAvisos, texto))
                        .doOnSuccess(v -> LOG.info("Aviso de riesgo alto enviado: " + a.enfermedad() + " en "
                                + a.provincia() + ", semana " + a.semanaEpi() + " de " + a.anio()))
                        .onErrorResume(e -> {
                            LOG.warning("No se pudo enviar el aviso de " + a.provincia() + ": " + e.getClass().getSimpleName());
                            return Mono.empty();
                        })
                        .then(Mono.delay(pausa))
                        .then());
    }

    @Override
    public Flux<Void> conversacion() {
        return mensajeria.recibir()
                .concatMap(m -> responder(m.texto())
                        .flatMap(texto -> mensajeria.enviar(m.chat(), texto))
                        .onErrorResume(e -> {
                            LOG.warning("No se pudo responder un comando: " + e.getClass().getSimpleName());
                            return Mono.empty();
                        }));
    }

    /**
     * Recuerda el último nivel de cada provincia y dice si acaba de pasar a alto. La primera
     * alerta de cada provincia solo sirve de referencia: sin ella, al arrancar el streaming
     * llegaría un aviso por cada provincia que ya estaba en alto.
     */
    boolean subeAAlto(Alerta a) {
        String anterior = niveles.put(a.enfermedad() + "|" + a.codProv() + "|" + a.horizonteSemanas(), a.nivel());
        return "alto".equals(a.nivel()) && anterior != null && !"alto".equals(anterior);
    }

    /**
     * Aviso de riesgo alto: una línea de título y el párrafo que redacta el modelo de lenguaje
     * (verificado cifra por cifra). Si no hay redacción, un texto fijo con los mismos datos.
     */
    Mono<String> mensajeAlerta(Alerta a) {
        LocalDate inicio = Semana.inicioDe(a.anio(), a.semanaEpi());
        String titulo = "🔴 Alerta de " + a.enfermedad() + " en " + a.provincia();
        String datos = a.casosSemana() == null ? ""
                : "\n\nCasos notificados " + TextoExplicacion.rango(inicio) + ": "
                + TextoExplicacion.cifra(a.casosSemana()) + ".";
        String sinRedaccion = "Riesgo alto de brote para la semana "
                + TextoExplicacion.rango(inicio.plusWeeks(a.horizonteSemanas())) + " (probabilidad "
                + TextoExplicacion.porcentaje(a.probabilidad()) + "). Conviene "
                + TextoExplicacion.prevencion(a.enfermedad()) + ".";
        return redaccion.redactar(a.enfermedad(), a.horizonteSemanas(), a.codProv(), a.anio(), a.semanaEpi())
                .map(r -> r.texto())
                .onErrorResume(e -> Mono.just(sinRedaccion))
                .defaultIfEmpty(sinRedaccion)
                .map(texto -> titulo + "\n\n" + texto + datos);
    }

    Mono<String> responder(String texto) {
        List<String> partes = new ArrayList<>(Arrays.asList(texto == null ? new String[0] : texto.strip().split("\\s+")));
        if (partes.isEmpty() || partes.get(0).isBlank()) {
            return Mono.just(AYUDA);
        }
        String comando = partes.remove(0).toLowerCase(Locale.ROOT).replaceAll("@.*$", "");
        String enfermedad = partes.stream().map(p -> p.toLowerCase(Locale.ROOT))
                .filter(Enfermedades::esValida).findFirst().orElse("dengue");
        partes.removeIf(p -> Enfermedades.esValida(p.toLowerCase(Locale.ROOT)));
        return switch (comando) {
            case "/riesgo" -> riesgo(enfermedad);
            case "/alertas" -> ultimasAlertas();
            case "/explica" -> explica(String.join(" ", partes), enfermedad);
            case "/start", "/ayuda", "/help" -> Mono.just(AYUDA);
            default -> Mono.just("No entendí ese mensaje. Esto es lo que puedo hacer:\n\n" + AYUDA);
        };
    }

    private Mono<String> riesgo(String enfermedad) {
        return consultas.riesgo(enfermedad, horizonte, null, null).take(5).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "Todavía no hay predicciones de " + enfermedad + ".";
            }
            RiesgoProvincia primera = lista.get(0);
            LocalDate inicio = Semana.inicioDe(primera.anio(), primera.semana());
            StringBuilder sb = new StringBuilder("Provincias con más riesgo de " + enfermedad + " para la semana "
                    + TextoExplicacion.rango(inicio.plusWeeks(horizonte)) + "\n(con datos hasta el "
                    + TextoExplicacion.fecha(inicio.plusDays(6)) + ")\n\n");
            for (RiesgoProvincia r : lista) {
                sb.append(ICONOS.getOrDefault(r.nivel(), "")).append(' ').append(r.provincia()).append(": riesgo ")
                        .append(r.nivel()).append(" (").append(TextoExplicacion.porcentaje(r.probabilidad()))
                        .append(")\n");
            }
            sb.append("\nPara saber por qué, escriba /explica y el nombre de la provincia.");
            return sb.toString();
        });
    }

    private Mono<String> ultimasAlertas() {
        return alertas.recientes(null, null, 5).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "No hay alertas registradas todavía.";
            }
            StringBuilder sb = new StringBuilder("Últimas alertas recibidas:\n\n");
            for (Alerta a : lista) {
                LocalDate pronostico = Semana.inicioDe(a.anio(), a.semanaEpi()).plusWeeks(a.horizonteSemanas());
                sb.append(ICONOS.getOrDefault(a.nivel(), "")).append(' ').append(a.provincia()).append(", ")
                        .append(a.enfermedad()).append(": riesgo ").append(a.nivel()).append(" (")
                        .append(TextoExplicacion.porcentaje(a.probabilidad())).append(") para la semana ")
                        .append(TextoExplicacion.rango(pronostico)).append('\n');
            }
            return sb.toString().strip();
        });
    }

    private Mono<String> explica(String provincia, String enfermedad) {
        if (provincia.isBlank()) {
            return Mono.just("Dígame la provincia, por ejemplo: /explica Guayas");
        }
        String buscada = normalizar(provincia);
        return consultas.riesgo(enfermedad, horizonte, null, null)
                .filter(r -> r.codProvincia().equals(provincia) || normalizar(r.provincia()).contains(buscada))
                .next()
                .flatMap(r -> redaccion.redactar(enfermedad, horizonte, r.codProvincia(), r.anio(), r.semana()))
                .map(r -> r.texto())
                .defaultIfEmpty("No encontré la provincia \"" + provincia + "\". Revise cómo está escrita, por ejemplo: /explica Los Ríos");
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }
}
