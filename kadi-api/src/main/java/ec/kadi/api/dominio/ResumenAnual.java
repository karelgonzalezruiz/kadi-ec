package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Casos nacionales de una enfermedad en un año, para las cifras de la landing y del dashboard.
 * {@code semanasConBrote} cuenta las semanas en que al menos una provincia superó su canal
 * endémico; {@code maxProvinciasEnBrote} es el pico de provincias en brote a la vez.
 */
public record ResumenAnual(String enfermedad, int anio, int semanas, double casos, int semanasConBrote,
                           int maxProvinciasEnBrote, Double lluviaMediaMm) {

    /** Agrupa la serie nacional semanal por año, en orden. */
    public static List<ResumenAnual> desde(String enfermedad, List<PuntoSerie> serie) {
        Map<Integer, List<PuntoSerie>> porAnio = new TreeMap<>();
        for (PuntoSerie p : serie) {
            porAnio.computeIfAbsent(p.anio(), a -> new ArrayList<>()).add(p);
        }
        List<ResumenAnual> salida = new ArrayList<>();
        porAnio.forEach((anio, puntos) -> {
            double casos = puntos.stream().mapToDouble(p -> p.casos() == null ? 0 : p.casos()).sum();
            int conBrote = (int) puntos.stream()
                    .filter(p -> p.provinciasEnBrote() != null && p.provinciasEnBrote() > 0).count();
            int maximo = puntos.stream()
                    .mapToInt(p -> p.provinciasEnBrote() == null ? 0 : p.provinciasEnBrote()).max().orElse(0);
            Double lluvia = puntos.stream().filter(p -> p.lluviaMm() != null)
                    .mapToDouble(PuntoSerie::lluviaMm).average().stream().boxed().findFirst()
                    .map(v -> Math.round(v * 100) / 100.0).orElse(null);
            salida.add(new ResumenAnual(enfermedad, anio, puntos.size(), Math.round(casos), conBrote, maximo, lluvia));
        });
        return salida;
    }
}
