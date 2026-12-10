package ec.kadi.api.aplicacion;

import ec.kadi.api.dominio.ErrorIngesta;
import ec.kadi.api.dominio.puertos.entrada.VigilarIngesta;
import ec.kadi.api.dominio.puertos.salida.RegistroErrores;
import java.time.Clock;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Registra y consulta los mensajes que la validación rechazó. */
public final class ServicioIngesta implements VigilarIngesta {

    private final RegistroErrores registro;
    private final Clock reloj;

    public ServicioIngesta(RegistroErrores registro, Clock reloj) {
        this.registro = registro;
        this.reloj = reloj;
    }

    @Override
    public Mono<ErrorIngesta> registrar(ErrorIngesta error) {
        if (error.motivo() == null || error.motivo().isBlank()) {
            return Mono.empty();
        }
        return registro.guardar(error.recibidoEn(reloj.instant()));
    }

    @Override
    public Flux<ErrorIngesta> recientes(int limite) {
        if (limite < 1 || limite > ServicioAlertas.LIMITE_MAXIMO) {
            throw new IllegalArgumentException("El límite debe estar entre 1 y " + ServicioAlertas.LIMITE_MAXIMO);
        }
        return registro.recientes(limite);
    }

    @Override
    public Mono<Map<String, Long>> porTopico() {
        return registro.porTopico();
    }
}
