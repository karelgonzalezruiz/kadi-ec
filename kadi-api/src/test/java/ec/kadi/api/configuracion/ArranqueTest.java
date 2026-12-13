package ec.kadi.api.configuracion;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import ec.kadi.api.adaptadores.entrada.rest.VigilanciaController;
import ec.kadi.api.adaptadores.entrada.websocket.AlertasWebSocket;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Levanta el contexto completo de Spring, sin PostgreSQL ni Kafka (R2DBC conecta recién al
 * consultar y los consumidores de Kafka no se inician). Detecta beans faltantes, como el
 * WebClient.Builder que en Spring Boot 4 vive en su propio módulo.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.sql.init.mode=never",
        "spring.kafka.listener.auto-startup=false",
        "kadi.telegram.token=",
        "kadi.boletin.revisar-minutos=0",
        "management.health.r2dbc.enabled=false"})
class ArranqueTest {

    @Autowired
    private ApplicationContext contexto;

    @Test
    void arrancaConTodosLosAdaptadores() {
        assertNotNull(contexto.getBean(VigilanciaController.class));
        assertNotNull(contexto.getBean(AlertasWebSocket.class));
    }
}
