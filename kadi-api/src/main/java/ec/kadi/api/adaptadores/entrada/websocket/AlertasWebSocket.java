package ec.kadi.api.adaptadores.entrada.websocket;

import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * WebSocket {@code /ws/alertas}: cada alerta nueva llega al navegador como un mensaje de
 * texto con el JSON de la alerta (mismos campos que {@code GET /api/alertas}).
 */
@Configuration
public class AlertasWebSocket implements WebSocketHandler {

    public static final String RUTA = "/ws/alertas";

    private final SeguirAlertas alertas;
    private final JsonMapper json;

    public AlertasWebSocket(SeguirAlertas alertas, JsonMapper json) {
        this.alertas = alertas;
        this.json = json;
    }

    @Override
    public Mono<Void> handle(WebSocketSession sesion) {
        Flux<WebSocketMessage> salida = alertas.enVivo()
                .map(a -> sesion.textMessage(json.writeValueAsString(a)))
                .takeUntilOther(sesion.closeStatus());
        return sesion.send(salida);
    }

    @Bean
    HandlerMapping rutaAlertasWebSocket() {
        return new SimpleUrlHandlerMapping(Map.of(RUTA, this), -1);
    }
}
