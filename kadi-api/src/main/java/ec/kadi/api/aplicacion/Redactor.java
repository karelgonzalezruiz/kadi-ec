package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import ec.kadi.api.dominio.puertos.salida.RedaccionesGuardadas;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.logging.Logger;
import reactor.core.publisher.Mono;

/**
 * Redacción verificada: pide el texto al modelo de lenguaje y lo acepta solo si no está vacío
 * y cada cifra que escribe aparece en los hechos. Si no, o si el modelo no responde, entrega
 * la plantilla. Así ningún texto de KADI contiene un número inventado.
 *
 * <p>Cada texto aceptado se redacta una sola vez: se guarda con la huella del modelo, las instrucciones y los hechos,
 * en memoria y en la base. Mientras los datos no cambien, sale de ahí al instante, también después de reiniciar; si
 * cambian (semana nueva, gaceta corregida, modelo reentrenado), cambian los hechos y se redacta otra vez. Si dos
 * pedidos llegan a la vez, comparten la misma redacción. La plantilla no se guarda: se vuelve a intentar con el
 * modelo pasados unos minutos.
 */
public final class Redactor {

    /** Texto aceptado y quién lo escribió. */
    public record Texto(String texto, String fuente, String modelo) {
    }

    private static final Logger LOG = Logger.getLogger(Redactor.class.getName());

    private static final int MAXIMO_EN_MEMORIA = 2000;
    private static final Duration SIEMPRE = Duration.ofDays(365);
    private static final Duration REINTENTO = Duration.ofMinutes(10);

    private final ModeloLenguaje modelo;
    private final RedaccionesGuardadas guardadas;
    private final Map<String, Mono<Texto>> textos = new ConcurrentHashMap<>();

    public Redactor(ModeloLenguaje modelo) {
        this(modelo, RedaccionesGuardadas.NINGUNA);
    }

    public Redactor(ModeloLenguaje modelo, RedaccionesGuardadas guardadas) {
        this.modelo = modelo;
        this.guardadas = guardadas;
    }

    public Mono<Texto> redactar(String sistema, String hechos, String plantilla) {
        return redactar(sistema, hechos, plantilla, texto -> true);
    }

    /** Con una revisión más, aparte de las cifras; si no la pasa, se reintenta una vez y luego va la plantilla. */
    public Mono<Texto> redactar(String sistema, String hechos, String plantilla, Predicate<String> revision) {
        if (textos.size() >= MAXIMO_EN_MEMORIA) {
            textos.clear();
        }
        String clave = huella(modelo.nombre(), sistema, hechos);
        return textos.computeIfAbsent(clave, c -> guardada(c)
                .switchIfEmpty(Mono.defer(() -> nueva(sistema, hechos, plantilla, revision, c)))
                .cache(t -> Redaccion.OLLAMA.equals(t.fuente()) ? SIEMPRE : REINTENTO, e -> Duration.ZERO, () -> Duration.ZERO));
    }

    private Mono<Texto> guardada(String clave) {
        return guardadas.buscar(clave)
                .map(g -> new Texto(g.texto(), Redaccion.OLLAMA, g.modelo()))
                .onErrorResume(e -> Mono.empty());
    }

    private Mono<Texto> nueva(String sistema, String hechos, String plantilla, Predicate<String> revision, String clave) {
        Texto respaldo = new Texto(plantilla, Redaccion.PLANTILLA, null);
        return intento(sistema, hechos, hechos, revision)
                // con los mismos hechos respondería lo mismo: el segundo intento lleva un recordatorio
                .switchIfEmpty(intento(sistema, hechos, hechos + "\n\nImportante: cíñete a estos hechos y cópialos tal cual.", revision))
                .map(texto -> new Texto(texto, Redaccion.OLLAMA, modelo.nombre()))
                .flatMap(t -> guardadas.guardar(clave, new RedaccionesGuardadas.Guardada(t.texto(), t.modelo()))
                        .onErrorResume(e -> Mono.empty())
                        .thenReturn(t))
                .defaultIfEmpty(respaldo)
                .onErrorReturn(respaldo);
    }

    /** SHA-256 del modelo, las instrucciones y los hechos. */
    static String huella(String nombreModelo, String sistema, String hechos) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256")
                    .digest((nombreModelo + "\u0000" + sistema + "\u0000" + hechos).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Mono<String> intento(String sistema, String hechos, String pedido, Predicate<String> revision) {
        return Mono.defer(() -> modelo.completar(sistema, "Hechos:\n" + pedido))
                .map(TextoExplicacion::limpiar)
                .filter(texto -> {
                    boolean sirve = !texto.isBlank() && TextoExplicacion.soloCifrasDe(texto, hechos) && revision.test(texto);
                    if (!sirve) {
                        LOG.info("Redacción descartada por no ceñirse a los hechos: " + texto);
                    }
                    return sirve;
                });
    }
}
