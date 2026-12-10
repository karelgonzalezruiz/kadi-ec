package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.puertos.entrada.RecibirAlertas;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.DifusorAlertas;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import java.time.Clock;
import java.util.logging.Logger;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Casos de uso de las alertas: registrar las que llegan y entregarlas a los clientes. */
public final class ServicioAlertas implements RecibirAlertas, SeguirAlertas {

    private static final Logger LOG = Logger.getLogger(ServicioAlertas.class.getName());
    static final int LIMITE_MAXIMO = 500;

    private final HistorialAlertas historial;
    private final DifusorAlertas difusor;
    private final Clock reloj;

    public ServicioAlertas(HistorialAlertas historial, DifusorAlertas difusor, Clock reloj) {
        this.historial = historial;
        this.difusor = difusor;
        this.reloj = reloj;
    }

    @Override
    public Mono<Alerta> recibir(Alerta alerta) {
        String problema = alerta.problema();
        if (problema != null) {
            LOG.warning(() -> "Alerta descartada (" + problema + "): " + alerta);
            return Mono.empty();
        }
        return historial.guardar(alerta.recibidaEn(reloj.instant()))
                .doOnNext(difusor::publicar);
    }

    @Override
    public Flux<Alerta> recientes(String enfermedad, String codProvincia, int limite) {
        if (enfermedad != null && !Enfermedades.esValida(enfermedad)) {
            throw new IllegalArgumentException("Enfermedad desconocida: " + enfermedad);
        }
        if (limite < 1) {
            throw new IllegalArgumentException("El límite debe ser positivo");
        }
        return historial.recientes(enfermedad, codProvincia, Math.min(limite, LIMITE_MAXIMO));
    }

    @Override
    public Flux<Alerta> enVivo() {
        return difusor.flujo();
    }
}
