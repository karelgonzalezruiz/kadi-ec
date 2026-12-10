package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.Simulacion;
import ec.kadi.api.dominio.VectorSemana;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.salida.VistasBatch;
import java.util.Map;
import reactor.core.publisher.Mono;

/** Explica predicciones y simula escenarios con la regresión logística de producción. */
public final class ServicioExplicacion implements ExplicarRiesgo {

    private final VistasBatch vistas;

    public ServicioExplicacion(VistasBatch vistas) {
        this.vistas = vistas;
    }

    @Override
    public Mono<Explicacion> explicar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana) {
        validar(enfermedad, horizonte, codProvincia, anio, semana);
        return Mono.zip(vistas.modeloLineal(enfermedad, horizonte), vector(enfermedad, codProvincia, anio, semana))
                .map(t -> explicacion(t.getT1(), t.getT2(), t.getT2().valores()));
    }

    @Override
    public Mono<Simulacion> simular(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana,
                                    ModeloLineal.Escenario escenario) {
        validar(enfermedad, horizonte, codProvincia, anio, semana);
        return Mono.zip(vistas.modeloLineal(enfermedad, horizonte), vector(enfermedad, codProvincia, anio, semana))
                .map(t -> new Simulacion(
                        explicacion(t.getT1(), t.getT2(), t.getT2().valores()),
                        explicacion(t.getT1(), t.getT2(), escenario.aplicar(t.getT2().valores())),
                        escenario));
    }

    private Mono<VectorSemana> vector(String enfermedad, String codProvincia, Integer anio, Integer semana) {
        return anio == null
                ? vistas.ultimasVariables(enfermedad, codProvincia)
                : vistas.variables(enfermedad, codProvincia, anio, semana);
    }

    private static Explicacion explicacion(ModeloLineal modelo, VectorSemana v, Map<String, Double> valores) {
        ModeloLineal.Evaluacion e = modelo.evaluar(valores, v.region());
        return new Explicacion(modelo.enfermedad(), modelo.horizonte(), v.codProvincia(), v.provincia(),
                v.anio(), v.semana(), Math.round(e.probabilidad() * 10_000) / 10_000.0, e.nivel(), e.umbral(),
                e.aportes());
    }

    private static void validar(String enfermedad, int horizonte, String codProvincia, Integer anio, Integer semana) {
        if (!Enfermedades.esValida(enfermedad)) {
            throw new IllegalArgumentException("Enfermedad desconocida: " + enfermedad);
        }
        if (!Enfermedades.horizonteValido(horizonte)) {
            throw new IllegalArgumentException("Horizonte inválido: " + horizonte);
        }
        if (codProvincia == null || !codProvincia.matches("\\d{2}")) {
            throw new IllegalArgumentException("Código de provincia inválido (dos dígitos INEC): " + codProvincia);
        }
        if ((anio == null) != (semana == null)) {
            throw new IllegalArgumentException("Indique año y semana juntos, o ninguno para la última semana");
        }
    }
}
