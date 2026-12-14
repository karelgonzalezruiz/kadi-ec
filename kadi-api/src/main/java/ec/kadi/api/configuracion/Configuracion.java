package ec.kadi.api.configuracion;

import ec.kadi.api.aplicacion.ServicioAlertas;
import ec.kadi.api.aplicacion.ServicioConsultas;
import ec.kadi.api.adaptadores.entrada.telegram.BotTelegram;
import ec.kadi.api.adaptadores.salida.ollama.ModeloLenguajeOllama;
import ec.kadi.api.adaptadores.salida.telegram.MensajeriaTelegram;
import ec.kadi.api.adaptadores.salida.pdf.BoletinPdf;
import ec.kadi.api.aplicacion.Redactor;
import ec.kadi.api.aplicacion.ServicioAnalista;
import ec.kadi.api.aplicacion.ServicioAvisos;
import ec.kadi.api.aplicacion.ServicioBoletin;
import ec.kadi.api.aplicacion.ServicioIngesta;
import ec.kadi.api.adaptadores.salida.kafka.ColaErroresKafka;
import ec.kadi.api.aplicacion.ServicioExplicacion;
import ec.kadi.api.aplicacion.ServicioRedaccion;
import ec.kadi.api.aplicacion.Sincronia;
import ec.kadi.api.dominio.Enfermedades;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.salida.ColaErrores;
import ec.kadi.api.dominio.puertos.salida.DifusorAlertas;
import ec.kadi.api.dominio.puertos.salida.RegistroErrores;
import ec.kadi.api.dominio.puertos.salida.HistorialAlertas;
import ec.kadi.api.dominio.puertos.salida.Mensajeria;
import ec.kadi.api.dominio.puertos.salida.ModeloLenguaje;
import ec.kadi.api.dominio.puertos.salida.RedaccionesGuardadas;
import ec.kadi.api.dominio.puertos.salida.Suscriptores;
import ec.kadi.api.dominio.puertos.salida.VistasBatch;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.CorsRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.web.reactive.config.WebFluxConfigurer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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
    ModeloLenguaje modeloLenguaje(WebClient.Builder builder,
                                  @Value("${kadi.ollama.url}") String url,
                                  @Value("${kadi.ollama.modelo}") String modelo,
                                  @Value("${kadi.ollama.segundos}") long segundos, JsonMapper json) {
        return new ModeloLenguajeOllama(builder, url, modelo, Duration.ofSeconds(segundos), json);
    }

    @Bean
    ServicioAnalista servicioAnalista(ModeloLenguaje modelo, ConsultarVigilancia consultas, ExplicarRiesgo explicaciones,
                                      SeguirAlertas alertas, @Value("${kadi.telegram.horizonte}") int horizonte) {
        return new ServicioAnalista(modelo, consultas, explicaciones, alertas, horizonte);
    }

    /** Un solo redactor para las explicaciones y el boletín: comparten lo ya redactado. */
    @Bean
    Redactor redactor(ModeloLenguaje modelo, RedaccionesGuardadas guardadas) {
        return new Redactor(modelo, guardadas);
    }

    @Bean
    ServicioRedaccion servicioRedaccion(ExplicarRiesgo explicaciones, Redactor redactor) {
        return new ServicioRedaccion(explicaciones, redactor);
    }

    @Bean
    Mensajeria mensajeria(WebClient.Builder builder, @Value("${kadi.telegram.token}") String token) {
        return new MensajeriaTelegram(builder, token);
    }

    @Bean
    ServicioAvisos servicioAvisos(SeguirAlertas alertas, ConsultarVigilancia consultas, ExplicarRiesgo explicaciones,
                                  RedactarExplicacion redaccion, Mensajeria mensajeria, Suscriptores suscriptores,
                                  @Value("${kadi.telegram.chat}") String chat,
                                  @Value("${kadi.telegram.horizonte}") int horizonte) {
        return new ServicioAvisos(alertas, consultas, explicaciones, redaccion, mensajeria, suscriptores, chat, horizonte,
                Duration.ofSeconds(1));
    }

    @Bean
    BotTelegram botTelegram(ServicioAvisos avisos, Mensajeria mensajeria) {
        return new BotTelegram(avisos, mensajeria);
    }

    @Bean
    ServicioBoletin servicioBoletin(ConsultarVigilancia consultas, Redactor redactor, Clock reloj,
                                    @Value("${kadi.telegram.horizonte}") int horizonte) {
        return new ServicioBoletin(consultas, redactor, new BoletinPdf(), reloj, horizonte);
    }

    /**
     * Deja redactados el boletín y la explicación de cada provincia al encender y cuando llegan datos nuevos, para
     * que nadie espere al modelo de lenguaje. Va de a un texto por vez y empieza por las provincias con más riesgo;
     * lo que ya está redactado con los mismos datos sale de la memoria o de la base sin llamar al modelo.
     */
    @Bean
    ApplicationRunner textosListos(ServicioBoletin boletines, ConsultarVigilancia consultas, RedactarExplicacion redaccion,
                                   @Value("${kadi.boletin.revisar-minutos}") long minutos) {
        return args -> {
            if (minutos > 0) {
                Flux.interval(Duration.ZERO, Duration.ofMinutes(minutos))
                        .onBackpressureDrop()
                        .concatMap(i -> boletines.generar(null, null).then()
                                .thenMany(explicaciones(consultas, redaccion))
                                .onErrorResume(e -> Mono.empty())
                                .then())
                        .subscribe();
            }
        };
    }

    /** La explicación redactada de cada provincia, con el mismo horizonte que pide la web. */
    private static Flux<?> explicaciones(ConsultarVigilancia consultas, RedactarExplicacion redaccion) {
        return Flux.fromIterable(Enfermedades.TODAS)
                .concatMap(e -> Sincronia.deConsulta(consultas, e, null, null, null)
                        .flatMapMany(h -> consultas.riesgo(e, h, null, null)
                                .concatMap(r -> redaccion.redactar(e, h, r.codProvincia(), null, null)
                                        .onErrorResume(x -> Mono.empty()))));
    }

    @Bean
    ServicioAlertas servicioAlertas(HistorialAlertas historial, DifusorAlertas difusor, Clock reloj, ColaErrores errores) {
        return new ServicioAlertas(historial, difusor, reloj, errores);
    }

    @Bean
    ColaErrores colaErrores(KafkaTemplate<String, String> kafka, JsonMapper json, Clock reloj) {
        return new ColaErroresKafka(kafka, json, reloj);
    }

    @Bean
    ServicioIngesta servicioIngesta(RegistroErrores registro, Clock reloj) {
        return new ServicioIngesta(registro, reloj);
    }

    /** El dashboard corre en otro puerto (Vite en desarrollo), así que la API acepta CORS. */
    @Override
    public void addCorsMappings(CorsRegistry registro) {
        registro.addMapping("/api/**").allowedOriginPatterns(origenes).allowedMethods("GET", "POST");
    }
}
