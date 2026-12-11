package ec.kadi.api.dominio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Boletín epidemiológico semanal: una sección por enfermedad (dengue y leptospirosis), el mapa
 * de provincias y la fecha de emisión. La semana del boletín es la última con datos; cada
 * sección indica la suya, porque una enfermedad puede ir una semana atrasada. En ese caso su
 * horizonte es una semana más largo, para que las dos pronostiquen la misma semana; {@code horizonte}
 * es el de la enfermedad al día.
 */
public record Boletin(int anio, int semana, int horizonte, List<Seccion> secciones, String geojson, Instant generado) {

    public LocalDate inicio() {
        return Semana.inicioDe(anio, semana);
    }

    public LocalDate fin() {
        return inicio().plusDays(6);
    }

    /** Lo que el boletín dice de una enfermedad en su última semana con datos. */
    public record Seccion(
            String enfermedad,
            int anio,
            int semana,
            int horizonte,
            String resumen,
            String fuenteResumen,
            String modeloLenguaje,
            List<RiesgoProvincia> provincias,
            List<PuntoSerie> serie,
            Comparacion comparacion,
            Metrica desempeno) {

        public LocalDate inicio() {
            return Semana.inicioDe(anio, semana);
        }

        public LocalDate fin() {
            return inicio().plusDays(6);
        }

        /** Primer día de la semana del pronóstico. */
        public LocalDate inicioPronostico() {
            return inicio().plusWeeks(horizonte);
        }

        public long enNivel(String nivel) {
            return provincias.stream().filter(p -> nivel.equals(p.nivel())).count();
        }

        public Seccion conResumen(String texto, String fuente, String modelo) {
            return new Seccion(enfermedad, anio, semana, horizonte, texto, fuente, modelo, provincias, serie,
                    comparacion, desempeno);
        }
    }
}
