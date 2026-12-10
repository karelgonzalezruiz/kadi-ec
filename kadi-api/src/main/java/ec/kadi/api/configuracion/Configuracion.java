package ec.kadi.api.configuracion;

import ec.kadi.api.aplicacion.ServicioAlertas;
import ec.kadi.api.aplicacion.ServicioConsultas;
import ec.kadi.api.aplicacion.ServicioExplicacion;
import ec.kadi.api.dominio.puertos.salida.DifusorAlertas;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import ec.kadi.api.dominio.puertos.salida.VistasBatch;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.CorsRegistry;
import org.springframework.web.reactive.config.WebFluxConfigurer;

/**
 * Ensambla el hexágono: los casos de uso no conocen Spring; aquí se conectan con los
 * adaptadores que implementan sus puertos de salida.
 */
@Configuration
public class Configuracion implements WebFluxConfigurer {

    private final String[] origenes;

    public Configuracion(@Value("${kadi.cors-origenes}") String[] origenes) {
        this.origenes = origenes;
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }

    @Bean
    ServicioConsultas servicioConsultas(VistasBatch vistas, HistorialAlertas historial) {
        return new ServicioConsultas(vistas, historial);
    }

    @Bean
    ServicioExplicacion servicioExplicacion(VistasBatch vistas) {
        return new ServicioExplicacion(vistas);
    }

    @Bean
    ServicioAlertas servicioAlertas(HistorialAlertas historial, DifusorAlertas difusor, Clock reloj) {
        return new ServicioAlertas(historial, difusor, reloj);
    }

    /** El dashboard corre en otro puerto (Vite en desarrollo), así que la API acepta CORS. */
    @Override
    public void addCorsMappings(CorsRegistry registro) {
        registro.addMapping("/api/**").allowedOriginPatterns(origenes).allowedMethods("GET");
    }
}
