package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.List;

/** Modelo ganador de una enfermedad y horizonte, con su umbral y las variables que más pesan. */
public record ModeloElegido(String enfermedad, int horizonte, String modelo, double umbral,
                            List<Importancia> importancias) {

    /** Peso relativo de una variable en el modelo. */
    public record Importancia(String variable, double peso) {
    }

    public ModeloElegido {
        importancias = List.copyOf(importancias);
    }

    /** Lee el formato que guarda kadi-ml: {@code "casos_lag1=0.213;lluvia_lag3=0.101"}. */
    public static List<Importancia> leerImportancias(String texto) {
        List<Importancia> lista = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return lista;
        }
        for (String par : texto.split(";")) {
            int igual = par.lastIndexOf('=');
            if (igual <= 0) {
                continue;
            }
            try {
                lista.add(new Importancia(par.substring(0, igual).trim(),
                        Double.parseDouble(par.substring(igual + 1).trim())));
            } catch (NumberFormatException e) {
                // se ignora un par mal formado; el resto sigue siendo útil
            }
        }
        return lista;
    }
}
