package ec.kadi.api.adaptadores.entrada.telegram;

import ec.kadi.api.dominio.puertos.entrada.AvisarAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import java.util.logging.Logger;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import reactor.core.Disposable;
import reactor.core.Disposables;

/** Arranca el bot al iniciar la API (si hay token) y lo detiene al apagarla. */
public final class BotTelegram implements ApplicationRunner, DisposableBean {

    private static final Logger LOG = Logger.getLogger(BotTelegram.class.getName());

    private final AvisarAlertas avisos;
    private final Mensajeria mensajeria;
    private final Disposable.Composite suscripciones = Disposables.composite();

    public BotTelegram(AvisarAlertas avisos, Mensajeria mensajeria) {
        this.avisos = avisos;
        this.mensajeria = mensajeria;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!mensajeria.activa()) {
            LOG.info("Bot de Telegram apagado: falta TELEGRAM_TOKEN");
            return;
        }
        suscripciones.add(avisos.presentarse().subscribe());
        suscripciones.add(avisos.avisos().subscribe());
        suscripciones.add(avisos.conversacion().subscribe());
        LOG.info("Bot de Telegram en marcha");
    }

    @Override
    public void destroy() {
        suscripciones.dispose();
    }
}
