package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.entrada.AvisarAlertas;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import java.text.Normalizer;
import java.time.Duration;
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
            KADI: alerta temprana de dengue y leptospirosis en Ecuador.
            /riesgo [dengue|leptospirosis]: las 5 provincias con más riesgo
            /alertas: las últimas alertas del streaming
            /explica <provincia> [dengue|leptospirosis]: por qué esa provincia tiene ese riesgo
            /ayuda: este mensaje""";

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

    Mono<String> mensajeAlerta(Alerta a) {
        String cabecera = "🔴 KADI: riesgo ALTO de " + a.enfermedad() + " en " + a.provincia() + "\n"
                + "Semana " + a.semanaEpi() + " de " + a.anio() + ", pronóstico a " + a.horizonteSemanas() + " semanas\n"
                + "Probabilidad " + TextoExplicacion.porcentaje(a.probabilidad())
                + (a.umbral() == null ? "" : " (umbral " + TextoExplicacion.porcentaje(a.umbral()) + ")")
                + " · puesto " + a.ranking() + " de 24"
                + (a.casosSemana() == null ? "" : "\nCasos esta semana: " + TextoExplicacion.cifra(a.casosSemana()));
        return redaccion.redactar(a.enfermedad(), a.horizonteSemanas(), a.codProv(), a.anio(), a.semanaEpi())
                .map(r -> cabecera + "\n\n" + r.texto())
                .onErrorResume(e -> Mono.just(cabecera))
                .defaultIfEmpty(cabecera);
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
            default -> Mono.just("No entendí ese mensaje.\n\n" + AYUDA);
        };
    }

    private Mono<String> riesgo(String enfermedad) {
        return consultas.riesgo(enfermedad, horizonte, null, null).take(5).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "Todavía no hay predicciones de " + enfermedad + ".";
            }
            RiesgoProvincia primera = lista.get(0);
            StringBuilder sb = new StringBuilder("Riesgo de " + enfermedad + " a " + horizonte + " semanas (semana "
                    + primera.semana() + " de " + primera.anio() + "):\n");
            for (RiesgoProvincia r : lista) {
                sb.append(r.ranking()).append(". ").append(r.provincia()).append(": ").append(r.nivel())
                        .append(", ").append(TextoExplicacion.porcentaje(r.probabilidad())).append('\n');
            }
            return sb.toString().strip();
        });
    }

    private Mono<String> ultimasAlertas() {
        return alertas.recientes(null, null, 5).collectList().map(lista -> {
            if (lista.isEmpty()) {
                return "No hay alertas registradas todavía.";
            }
            StringBuilder sb = new StringBuilder("Últimas alertas:\n");
            for (Alerta a : lista) {
                sb.append("- ").append(a.provincia()).append(", ").append(a.enfermedad()).append(": ").append(a.nivel())
                        .append(" (").append(TextoExplicacion.porcentaje(a.probabilidad())).append("), semana ")
                        .append(a.semanaEpi()).append(" de ").append(a.anio()).append('\n');
            }
            return sb.toString().strip();
        });
    }

    private Mono<String> explica(String provincia, String enfermedad) {
        if (provincia.isBlank()) {
            return Mono.just("Indique la provincia, por ejemplo: /explica Guayas");
        }
        String buscada = normalizar(provincia);
        return consultas.riesgo(enfermedad, horizonte, null, null)
                .filter(r -> r.codProvincia().equals(provincia) || normalizar(r.provincia()).contains(buscada))
                .next()
                .flatMap(r -> redaccion.redactar(enfermedad, horizonte, r.codProvincia(), r.anio(), r.semana()))
                .map(r -> r.texto())
                .defaultIfEmpty("No encontré la provincia \"" + provincia + "\".");
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }
}
