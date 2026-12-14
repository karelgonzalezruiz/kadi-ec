package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.TextoExplicacion;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import reactor.core.publisher.Mono;

/**
 * Redacta la explicación con el modelo de lenguaje local y cae a la plantilla si el modelo
 * no responde, responde vacío o escribe algo que no está en los hechos. El {@link Redactor} guarda cada
 * texto con sus hechos como clave: la misma explicación no se redacta dos veces, y si los datos cambian
 * (aunque sea la misma semana, por un reentrenamiento) se redacta de nuevo.
 */
public final class ServicioRedaccion implements RedactarExplicacion {

    private final ExplicarRiesgo explicaciones;
    private final Redactor redactor;

    public ServicioRedaccion(ExplicarRiesgo explicaciones, ModeloLenguaje modelo) {
        this(explicaciones, new Redactor(modelo));
    }

    public ServicioRedaccion(ExplicarRiesgo explicaciones, Redactor redactor) {
        this.explicaciones = explicaciones;
        this.redactor = redactor;
    }

    @Override
    public Mono<Redaccion> redactar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana) {
        return explicaciones.explicar(enfermedad, horizonte, codProvincia, anio, semana).flatMap(this::redactar);
    }

    Mono<Redaccion> redactar(Explicacion e) {
        return redactor.redactar(TextoExplicacion.SISTEMA, TextoExplicacion.hechos(e), TextoExplicacion.plantilla(e),
                        texto -> TextoExplicacion.fiel(texto, e))
                .map(t -> new Redaccion(t.texto(), t.fuente(), t.modelo(), e));
    }
}
