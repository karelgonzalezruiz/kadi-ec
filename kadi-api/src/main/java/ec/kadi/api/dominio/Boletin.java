package ec.kadi.api.dominio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Contenido del boletín epidemiológico semanal de una enfermedad.
 *
 * @param provincias riesgo de las 24 provincias en la semana, por ranking
 * @param serie serie nacional de las últimas semanas, terminando en la del boletín
 * @param desempeno métricas del modelo ganador en la prueba fuera de muestra (puede ser nula)
 * @param fuenteResumen {@code ollama} o {@code plantilla}
 */
public record Boletin(
        String enfermedad,
        int horizonte,
        int anio,
        int semana,
        LocalDate inicio,
        LocalDate fin,
        String resumen,
        String fuenteResumen,
        String modeloLenguaje,
        List<RiesgoProvincia> provincias,
        List<PuntoSerie> serie,
        String geojson,
        Metrica desempeno,
        Instant generado) {

    public Boletin {
        provincias = List.copyOf(provincias);
        serie = List.copyOf(serie);
    }

    public long enNivel(String nivel) {
        return provincias.stream().filter(p -> nivel.equals(p.nivel())).count();
    }
}
