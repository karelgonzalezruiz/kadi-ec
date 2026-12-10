package ec.kadi.api.dominio;

/**
 * Resultado del simulador: el riesgo observado y el del escenario, con sus explicaciones.
 *
 * @param cambioPuntos cambio de probabilidad del escenario frente a lo observado, en puntos porcentuales
 */
public record Simulacion(Explicacion observado, Explicacion simulado, ModeloLineal.Escenario escenario,
                         double cambioPuntos) {

    public Simulacion(Explicacion observado, Explicacion simulado, ModeloLineal.Escenario escenario) {
        this(observado, simulado, escenario,
                Math.round((simulado.probabilidad() - observado.probabilidad()) * 1000) / 10.0);
    }
}
