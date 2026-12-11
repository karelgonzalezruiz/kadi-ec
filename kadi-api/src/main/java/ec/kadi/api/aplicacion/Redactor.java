package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.function.Predicate;
import reactor.core.publisher.Mono;

/**
 * Redacción verificada: pide el texto al modelo de lenguaje y lo acepta solo si no está vacío
 * y cada cifra que escribe aparece en los hechos. Si no, o si el modelo no responde, entrega
 * la plantilla. Así ningún texto de KADI contiene un número inventado.
 */
public final class Redactor {

    /** Texto aceptado y quién lo escribió. */
    public record Texto(String texto, String fuente, String modelo) {
    }

    private final ModeloLenguaje modelo;

    public Redactor(ModeloLenguaje modelo) {
        this.modelo = modelo;
    }

    public Mono<Texto> redactar(String sistema, String hechos, String plantilla) {
        return redactar(sistema, hechos, plantilla, texto -> true);
    }

    /** Con una revisión más, aparte de las cifras; si no la pasa, se reintenta una vez y luego va la plantilla. */
    public Mono<Texto> redactar(String sistema, String hechos, String plantilla, Predicate<String> revision) {
        Texto respaldo = new Texto(plantilla, Redaccion.PLANTILLA, null);
        Mono<String> intento = Mono.defer(() -> modelo.completar(sistema, "Hechos:\n" + hechos))
                .map(TextoExplicacion::limpiar)
                .filter(texto -> !texto.isBlank() && TextoExplicacion.soloCifrasDe(texto, hechos) && revision.test(texto));
        return intento.switchIfEmpty(intento)
                .map(texto -> new Texto(texto, Redaccion.OLLAMA, modelo.nombre()))
                .defaultIfEmpty(respaldo)
                .onErrorReturn(respaldo);
    }
}
