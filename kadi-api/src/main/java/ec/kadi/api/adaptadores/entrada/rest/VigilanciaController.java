package ec.kadi.api.adaptadores.entrada.rest;

import ec.kadi.api.aplicacion.Sincronia;
import ec.kadi.api.dominio.Alerta;
import ec.kadi.api.dominio.Curvas;
import ec.kadi.api.dominio.ErrorIngesta;
import ec.kadi.api.dominio.Estado;
import ec.kadi.api.dominio.Explicacion;
import ec.kadi.api.dominio.Metrica;
import ec.kadi.api.dominio.ModeloElegido;
import ec.kadi.api.dominio.ModeloLineal;
import ec.kadi.api.dominio.PuntoSerie;
import ec.kadi.api.dominio.RiesgoProvincia;
import ec.kadi.api.dominio.Redaccion;
import ec.kadi.api.dominio.ResumenAnual;
import ec.kadi.api.dominio.Semana;
import ec.kadi.api.dominio.Simulacion;
import ec.kadi.api.dominio.puertos.entrada.ConsultarVigilancia;
import ec.kadi.api.dominio.chat.ContextoChat;
import ec.kadi.api.dominio.chat.MensajeChat;
import ec.kadi.api.dominio.chat.RespuestaAnalista;
import ec.kadi.api.dominio.puertos.entrada.ConversarAnalista;
import ec.kadi.api.dominio.puertos.entrada.ExplicarRiesgo;
import ec.kadi.api.dominio.puertos.entrada.GenerarBoletin;
import ec.kadi.api.dominio.puertos.entrada.RedactarExplicacion;
import ec.kadi.api.dominio.puertos.entrada.SeguirAlertas;
import ec.kadi.api.dominio.puertos.entrada.VigilarIngesta;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.r2dbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * API REST del dashboard. Todas las respuestas usan nombres de campo en snake_case, igual
 * que los mensajes de Kafka.
 */
@RestController
@RequestMapping("/api")
public class VigilanciaController {

    private final ConsultarVigilancia consultas;
    private final SeguirAlertas alertas;
    private final ExplicarRiesgo explicaciones;
    private final RedactarExplicacion redaccion;
    private final VigilarIngesta ingesta;
    private final GenerarBoletin boletines;
    private final ConversarAnalista analista;

    public VigilanciaController(ConsultarVigilancia consultas, SeguirAlertas alertas, ExplicarRiesgo explicaciones,
                                RedactarExplicacion redaccion, VigilarIngesta ingesta, GenerarBoletin boletines,
                                ConversarAnalista analista) {
        this.ingesta = ingesta;
        this.boletines = boletines;
        this.analista = analista;
        this.consultas = consultas;
        this.alertas = alertas;
        this.explicaciones = explicaciones;
        this.redaccion = redaccion;
    }

    /** Mensaje del chat: {@code rol} es usuario o asistente. */
    public record MensajePeticion(String rol, String texto) {
    }

    /** Lo que se está mirando en el dashboard: enfermedad y código INEC de la provincia (los dos opcionales). */
    public record ContextoPeticion(String enfermedad, String provincia) {
    }

    /** Conversación con el chat analista, del mensaje más viejo al más nuevo. */
    public record PeticionChat(List<MensajePeticion> mensajes, ContextoPeticion contexto) {
    }

    /** Chat analista: preguntas en lenguaje natural respondidas con los datos de KADI (Ollama local). */
    @PostMapping("/chat")
    public Mono<RespuestaAnalista> chat(@RequestBody PeticionChat peticion) {
        if (peticion == null || peticion.mensajes() == null) {
            return Mono.error(new IllegalArgumentException("Falta la lista de mensajes"));
        }
        List<MensajeChat> historial = peticion.mensajes().stream().map(m -> {
            String rol = m.rol() == null ? "" : switch (m.rol().toLowerCase()) {
                case "usuario", "user" -> "user";
                case "asistente", "assistant" -> "assistant";
                default -> m.rol();
            };
            return new MensajeChat(rol, m.texto(), List.of(), null);
        }).toList();
        ContextoChat contexto = peticion.contexto() == null ? ContextoChat.NINGUNO
                : new ContextoChat(peticion.contexto().enfermedad(), peticion.contexto().provincia());
        return analista.responder(historial, contexto)
                .onErrorMap(e -> !(e instanceof IllegalArgumentException), ModeloNoDisponible::new);
    }

    /** Ollama no está levantado (perfil llm) o no respondió a tiempo. */
    static final class ModeloNoDisponible extends RuntimeException {
        ModeloNoDisponible(Throwable causa) {
            super("El chat analista no está disponible: el modelo de lenguaje (Ollama) no respondió.", causa);
        }
    }

    /** Boletín epidemiológico semanal en PDF con dengue y leptospirosis (mapas, tendencia, tabla y análisis). */
    @GetMapping("/boletin")
    public Mono<ResponseEntity<byte[]>> boletin(@RequestParam(required = false) Integer anio,
                                                @RequestParam(required = false) Integer semana) {
        return boletines.generar(anio, semana)
                .map(d -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                ContentDisposition.inline().filename(d.nombre()).build().toString())
                        .body(d.contenido()));
    }

    /** Últimos mensajes rechazados por la validación (dead letter queue ingesta-errores). */
    @GetMapping("/ingesta/errores")
    public Flux<ErrorIngesta> erroresIngesta(@RequestParam(defaultValue = "50") int limite) {
        return ingesta.recientes(limite);
    }

    /** Cantidad de mensajes rechazados por tópico. */
    @GetMapping("/ingesta/resumen")
    public Mono<java.util.Map<String, Long>> resumenIngesta() {
        return ingesta.porTopico();
    }

    /** La misma explicación redactada en un párrafo por el modelo de lenguaje local (Ollama). */
    @GetMapping("/explicacion/texto")
    public Mono<Redaccion> explicacionTexto(@RequestParam(defaultValue = "dengue") String enfermedad,
                                            @RequestParam(required = false) Integer horizonte,
                                            @RequestParam String provincia,
                                            @RequestParam(required = false) Integer anio,
                                            @RequestParam(required = false) Integer semana) {
        return Sincronia.deConsulta(consultas, enfermedad, horizonte, anio, semana)
                .flatMap(h -> redaccion.redactar(enfermedad, h, provincia, anio, semana)).switchIfEmpty(sinDatos());
    }

    /** Por qué una provincia tiene ese riesgo: aporte de cada variable (gráfico de cascada). */
    @GetMapping("/explicacion")
    public Mono<Explicacion> explicacion(@RequestParam(defaultValue = "dengue") String enfermedad,
                                         @RequestParam(required = false) Integer horizonte,
                                         @RequestParam String provincia,
                                         @RequestParam(required = false) Integer anio,
                                         @RequestParam(required = false) Integer semana) {
        return Sincronia.deConsulta(consultas, enfermedad, horizonte, anio, semana)
                .flatMap(h -> explicaciones.explicar(enfermedad, h, provincia, anio, semana)).switchIfEmpty(sinDatos());
    }

    /**
     * Simulador "¿y si llueve?": riesgo de la provincia con lluvia multiplicada por
     * {@code factor_lluvia}, otra agua estancada o cambios de temperatura y humedad.
     */
    @GetMapping("/simulador")
    public Mono<Simulacion> simulador(@RequestParam(defaultValue = "dengue") String enfermedad,
                                      @RequestParam(required = false) Integer horizonte,
                                      @RequestParam String provincia,
                                      @RequestParam(required = false) Integer anio,
                                      @RequestParam(required = false) Integer semana,
                                      @RequestParam(name = "factor_lluvia", defaultValue = "1") double factorLluvia,
                                      @RequestParam(name = "agua_pct", required = false) Double aguaPct,
                                      @RequestParam(name = "delta_temperatura", defaultValue = "0") double deltaTemperatura,
                                      @RequestParam(name = "delta_humedad", defaultValue = "0") double deltaHumedad) {
        return Sincronia.deConsulta(consultas, enfermedad, horizonte, anio, semana)
                .flatMap(h -> explicaciones.simular(enfermedad, h, provincia, anio, semana,
                        new ModeloLineal.Escenario(factorLluvia, aguaPct, deltaTemperatura, deltaHumedad)))
                .switchIfEmpty(sinDatos());
    }

    /** Límites de las 24 provincias (FeatureCollection de GeoJSON, geometría simplificada). */
    @GetMapping(value = "/provincias", produces = "application/geo+json")
    public Mono<String> provincias() {
        return consultas.provinciasGeoJson();
    }

    @GetMapping("/estado")
    public Mono<Estado> estado() {
        return consultas.estado();
    }

    @GetMapping("/semanas")
    public Flux<Semana> semanas(@RequestParam(defaultValue = "dengue") String enfermedad) {
        return consultas.semanas(enfermedad);
    }

    /**
     * Mapa y ranking: riesgo de cada provincia en una semana (por defecto, la última). Sin horizonte ni
     * semana, las dos enfermedades apuntan a la misma semana de pronóstico, como en el bot y el boletín.
     */
    @GetMapping("/riesgo")
    public Flux<RiesgoProvincia> riesgo(@RequestParam(defaultValue = "dengue") String enfermedad,
                                        @RequestParam(required = false) Integer horizonte,
                                        @RequestParam(required = false) Integer anio,
                                        @RequestParam(required = false) Integer semana) {
        return Sincronia.deConsulta(consultas, enfermedad, horizonte, anio, semana)
                .flatMapMany(h -> consultas.riesgo(enfermedad, h, anio, semana));
    }

    /**
     * Casos frente a lluvia por semana. Sin {@code provincia}, la serie nacional.
     * {@code desde} y {@code hasta} con formato año-semana, por ejemplo 2023-40.
     */
    @GetMapping("/series")
    public Flux<PuntoSerie> series(@RequestParam(defaultValue = "dengue") String enfermedad,
                                   @RequestParam(defaultValue = "3") int horizonte,
                                   @RequestParam(required = false) String provincia,
                                   @RequestParam(required = false) String desde,
                                   @RequestParam(required = false) String hasta) {
        if (provincia != null && !provincia.matches("\\d{2}")) {
            throw new IllegalArgumentException("Código de provincia inválido (dos dígitos INEC): " + provincia);
        }
        return consultas.serie(enfermedad, horizonte, provincia,
                desde == null ? null : Semana.clave(desde), hasta == null ? null : Semana.clave(hasta));
    }

    @GetMapping("/metricas")
    public Flux<Metrica> metricas(@RequestParam(required = false) String enfermedad) {
        return consultas.metricas(enfermedad);
    }

    /** Curvas ROC y precisión-recall del modelo ganador (validación 2022-2024 y prueba 2025-2026). */
    @GetMapping("/metricas/curvas")
    public Mono<Curvas> curvas(@RequestParam(defaultValue = "dengue") String enfermedad,
                               @RequestParam(defaultValue = "3") int horizonte) {
        return consultas.curvas(enfermedad, horizonte);
    }

    /** Casos nacionales por año, semanas con brote y pico de provincias en brote. */
    @GetMapping("/resumen")
    public Flux<ResumenAnual> resumen(@RequestParam(required = false) String enfermedad) {
        return consultas.resumen(enfermedad);
    }

    @GetMapping("/modelos")
    public Flux<ModeloElegido> modelos() {
        return consultas.modelos();
    }

    /** Cuánto pesa cada variable en el pronóstico, con todas las del modelo. */
    @GetMapping("/modelos/pesos")
    public Flux<ModeloElegido.Importancia> pesos(@RequestParam(defaultValue = "dengue") String enfermedad,
                                                 @RequestParam(defaultValue = "3") int horizonte) {
        return consultas.pesos(enfermedad, horizonte);
    }

    /** Historial de alertas recibidas por streaming, de la más reciente a la más antigua. */
    @GetMapping("/alertas")
    public Flux<Alerta> alertas(@RequestParam(required = false) String enfermedad,
                                @RequestParam(required = false) String provincia,
                                @RequestParam(defaultValue = "50") int limite) {
        return alertas.recientes(enfermedad, provincia, limite);
    }

    /** Alternativa al WebSocket con Server-Sent Events (EventSource en el navegador). */
    @GetMapping(value = "/alertas/en-vivo", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<Alerta> alertasEnVivo() {
        return alertas.enVivo();
    }

    private static <T> Mono<T> sinDatos() {
        return Mono.error(() -> new NoSuchElementException("No hay datos de esa provincia y semana"));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ProblemDetail sinDatos(NoSuchElementException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ModeloNoDisponible.class)
    public ProblemDetail modeloNoDisponible(ModeloNoDisponible e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    /** Instalación nueva: las tablas las crea el motor cuando termina de preparar los datos. */
    @ExceptionHandler(BadSqlGrammarException.class)
    public ProblemDetail preparando(BadSqlGrammarException e) {
        if (e.getR2dbcException() != null && "42P01".equals(e.getR2dbcException().getSqlState())) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "KADI está preparando los datos por primera vez.");
        }
        throw e;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail parametroInvalido(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
