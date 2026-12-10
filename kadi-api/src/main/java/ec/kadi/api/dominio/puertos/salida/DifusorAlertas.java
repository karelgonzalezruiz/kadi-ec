package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.Alerta;
import reactor.core.publisher.Flux;

/** Difusión de alertas a los clientes conectados (Observer; puerto de salida). */
public interface DifusorAlertas {

    void publicar(Alerta alerta);

    Flux<Alerta> flujo();
}
