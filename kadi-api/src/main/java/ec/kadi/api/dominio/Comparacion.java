package ec.kadi.api.dominio;

import java.util.List;

/**
 * Casos nacionales de la semana del boletín frente a la semana anterior, a la misma semana del
 * año pasado y, en lo que va del año, frente a la misma fecha del año pasado. Se calcula con la
 * serie nacional desde la semana 1 del año anterior.
 *
 * @param estimada          los casos de la semana se interpolaron (el MSP no publicó gaceta)
 * @param anteriorEstimada  los casos de la semana anterior son estimados
 * @param pasadaEstimada    los de la misma semana del año pasado son estimados
 * @param semanasEstimadas  semanas del año en curso con casos interpolados
 */
public record Comparacion(
        int anio,
        int semana,
        Double casos,
        Double semanaAnterior,
        Double mismaSemanaAnioPasado,
        Double acumulado,
        Double acumuladoAnioPasado,
        Integer provinciasEnBrote,
        boolean estimada,
        boolean anteriorEstimada,
        boolean pasadaEstimada,
        int semanasEstimadas) {

    public static Comparacion de(List<PuntoSerie> serie, int anio, int semana) {
        PuntoSerie actual = null;
        PuntoSerie previa = null;
        PuntoSerie pasada = null;
        double acumulado = 0;
        double acumuladoPasado = 0;
        boolean hayAcumulado = false;
        boolean hayPasado = false;
        int estimadas = 0;
        for (PuntoSerie p : serie) {
            if (p.anio() == anio && p.semana() == semana) {
                actual = p;
            } else if (Semana.clave(p.anio(), p.semana()) < Semana.clave(anio, semana)) {
                previa = p;
            }
            if (p.anio() == anio - 1 && p.semana() == semana) {
                pasada = p;
            }
            if (p.casos() != null && p.semana() <= semana) {
                if (p.anio() == anio) {
                    acumulado += p.casos();
                    hayAcumulado = true;
                } else if (p.anio() == anio - 1) {
                    acumuladoPasado += p.casos();
                    hayPasado = true;
                }
            }
            if (p.anio() == anio && p.semana() <= semana && Boolean.TRUE.equals(p.estimada())) {
                estimadas++;
            }
        }
        return new Comparacion(anio, semana, actual == null ? null : actual.casos(),
                previa == null ? null : previa.casos(), pasada == null ? null : pasada.casos(),
                hayAcumulado ? acumulado : null, hayPasado ? acumuladoPasado : null,
                actual == null ? null : actual.provinciasEnBrote(),
                esEstimada(actual), esEstimada(previa), esEstimada(pasada), estimadas);
    }

    private static boolean esEstimada(PuntoSerie p) {
        return p != null && Boolean.TRUE.equals(p.estimada());
    }

    /** Cambio porcentual de {@code actual} frente a {@code base}; nulo si falta alguno o la base es 0. */
    public static Double cambio(Double actual, Double base) {
        return actual == null || base == null || base == 0 ? null : (actual - base) / base * 100;
    }

    public Double cambioSemanal() {
        return cambio(casos, semanaAnterior);
    }

    public Double cambioAnual() {
        return cambio(casos, mismaSemanaAnioPasado);
    }

    public Double cambioAcumulado() {
        return cambio(acumulado, acumuladoAnioPasado);
    }
}
