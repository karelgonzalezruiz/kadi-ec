package ec.kadi.api.dominio.puertos.entrada;

import reactor.core.publisher.Flux;

/** Bot de avisos: alertas nuevas al chat de vigilancia y respuestas a comandos (puerto de entrada). */
public interface AvisarAlertas {

    /** Envía un aviso cada vez que una provincia pasa a riesgo alto; no termina. */
    Flux<Void> avisos();

    /** Responde los comandos que llegan al bot; no termina. */
    Flux<Void> conversacion();
}
