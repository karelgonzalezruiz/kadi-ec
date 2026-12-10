package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Mono;

/**
 * Redacta la explicación con el modelo de lenguaje local y cae a la plantilla si el modelo
 * no responde, responde vacío o escribe una cifra que no está en los hechos. Las redacciones
 * del modelo se guardan en memoria: la misma predicción no se redacta dos veces.
 */
public final class ServicioRedaccion implements RedactarExplicacion {

    private static final int MAXIMO_EN_MEMORIA = 1000;

    private final ExplicarRiesgo explicaciones;
    private final ModeloLenguaje modelo;
    private final Map<String, Redaccion> redactadas = new ConcurrentHashMap<>();

    public ServicioRedaccion(ExplicarRiesgo explicaciones, ModeloLenguaje modelo) {
        this.explicaciones = explicaciones;
        this.modelo = modelo;
    }

    @Override
    public Mono<Redaccion> redactar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana) {
        return explicaciones.explicar(enfermedad, horizonte, codProvincia, anio, semana).flatMap(this::redactar);
    }

    Mono<Redaccion> redactar(Explicacion e) {
        String clave = e.enfermedad() + "|" + e.horizonte() + "|" + e.codProvincia() + "|" + e.anio() + "|" + e.semana();
        Redaccion guardada = redactadas.get(clave);
        if (guardada != null) {
            return Mono.just(guardada);
        }
        String hechos = TextoExplicacion.hechos(e);
        Redaccion respaldo = new Redaccion(TextoExplicacion.plantilla(e), Redaccion.PLANTILLA, null, e);
        return modelo.completar(TextoExplicacion.SISTEMA, "Hechos:\n" + hechos)
                .map(TextoExplicacion::limpiar)
                .filter(texto -> !texto.isBlank() && TextoExplicacion.soloCifrasDe(texto, hechos))
                .map(texto -> {
                    Redaccion r = new Redaccion(texto, Redaccion.OLLAMA, modelo.nombre(), e);
                    if (redactadas.size() >= MAXIMO_EN_MEMORIA) {
                        redactadas.clear();
                    }
                    redactadas.put(clave, r);
                    return r;
                })
                .defaultIfEmpty(respaldo)
                .onErrorReturn(respaldo);
    }
}
