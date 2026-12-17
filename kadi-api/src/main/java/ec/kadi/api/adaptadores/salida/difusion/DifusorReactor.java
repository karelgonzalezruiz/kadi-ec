package ec.kadi.api.adaptadores.salida.difusion;

import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.puertos.salida.DifusorAlertas;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Difunde cada alerta a todos sus suscriptores (el WebSocket y los avisos del bot) con un sink de
 * Reactor. Un cliente lento pierde alertas en lugar de frenar a los demás; el historial
 * completo queda en PostgreSQL.
 */
@Component
public class DifusorReactor implements DifusorAlertas {

    private final Sinks.Many<Alerta> sink = Sinks.many().multicast().directBestEffort();

    @Override
    public synchronized void publicar(Alerta alerta) {
        // sin clientes conectados el sink rechaza la alerta, y está bien: nadie la espera
        sink.tryEmitNext(alerta);
    }

    @Override
    public Flux<Alerta> flujo() {
        return sink.asFlux();
    }
}
