package ec.kadi.common;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Catálogo de las 24 provincias (códigos DPA del INEC) y sus límites terrestres.
 *
 * <p>La vecindad se usa para el rezago espacial: los casos de las provincias que
 * limitan con una provincia anticipan los suyos. Galápagos no tiene vecinas.
 */
public final class Provincias {

    private static final List<Provincia> TODAS = List.of(
            new Provincia("01", "Azuay", Region.SIERRA),
            new Provincia("02", "Bolívar", Region.SIERRA),
            new Provincia("03", "Cañar", Region.SIERRA),
            new Provincia("04", "Carchi", Region.SIERRA),
            new Provincia("05", "Cotopaxi", Region.SIERRA),
            new Provincia("06", "Chimborazo", Region.SIERRA),
            new Provincia("07", "El Oro", Region.COSTA),
            new Provincia("08", "Esmeraldas", Region.COSTA),
            new Provincia("09", "Guayas", Region.COSTA),
            new Provincia("10", "Imbabura", Region.SIERRA),
            new Provincia("11", "Loja", Region.SIERRA),
            new Provincia("12", "Los Ríos", Region.COSTA),
            new Provincia("13", "Manabí", Region.COSTA),
            new Provincia("14", "Morona Santiago", Region.AMAZONIA),
            new Provincia("15", "Napo", Region.AMAZONIA),
            new Provincia("16", "Pastaza", Region.AMAZONIA),
            new Provincia("17", "Pichincha", Region.SIERRA),
            new Provincia("18", "Tungurahua", Region.SIERRA),
            new Provincia("19", "Zamora Chinchipe", Region.AMAZONIA),
            new Provincia("20", "Galápagos", Region.INSULAR),
            new Provincia("21", "Sucumbíos", Region.AMAZONIA),
            new Provincia("22", "Orellana", Region.AMAZONIA),
            new Provincia("23", "Santo Domingo de los Tsáchilas", Region.COSTA),
            new Provincia("24", "Santa Elena", Region.COSTA));

    /** Límites terrestres; cada par se declara una vez y se completa en ambos sentidos. */
    private static final String[][] LIMITES = {
            {"01", "03"}, {"01", "09"}, {"01", "07"}, {"01", "11"}, {"01", "19"}, {"01", "14"},
            {"02", "05"}, {"02", "12"}, {"02", "09"}, {"02", "06"}, {"02", "18"},
            {"03", "06"}, {"03", "09"}, {"03", "14"},
            {"04", "08"}, {"04", "10"}, {"04", "21"},
            {"05", "17"}, {"05", "15"}, {"05", "18"}, {"05", "12"}, {"05", "23"},
            {"06", "18"}, {"06", "14"}, {"06", "09"},
            {"07", "09"}, {"07", "11"},
            {"08", "10"}, {"08", "17"}, {"08", "23"}, {"08", "13"},
            {"09", "13"}, {"09", "12"}, {"09", "24"},
            {"10", "17"}, {"10", "21"},
            {"11", "19"},
            {"12", "23"}, {"12", "13"},
            {"13", "23"}, {"13", "24"},
            {"14", "16"}, {"14", "18"}, {"14", "19"},
            {"15", "21"}, {"15", "22"}, {"15", "16"}, {"15", "18"}, {"15", "17"},
            {"16", "22"}, {"16", "18"},
            {"17", "21"}, {"17", "23"},
            {"21", "22"},
    };

    private static final Map<String, Set<String>> VECINOS = construirVecinos();

    private Provincias() {
    }

    public static List<Provincia> todas() {
        return TODAS;
    }

    public static Optional<Provincia> porCodigo(String codigo) {
        return TODAS.stream().filter(p -> p.codigo().equals(codigo)).findFirst();
    }

    /** Códigos de las provincias que limitan con la indicada (vacío para Galápagos). */
    public static Set<String> vecinosDe(String codigo) {
        return VECINOS.getOrDefault(codigo, Set.of());
    }

    private static Map<String, Set<String>> construirVecinos() {
        Map<String, Set<String>> mapa = new TreeMap<>();
        for (Provincia p : TODAS) {
            mapa.put(p.codigo(), new TreeSet<>());
        }
        for (String[] par : LIMITES) {
            mapa.get(par[0]).add(par[1]);
            mapa.get(par[1]).add(par[0]);
        }
        mapa.replaceAll((k, v) -> Collections.unmodifiableSet(v));
        return Collections.unmodifiableMap(mapa);
    }
}
