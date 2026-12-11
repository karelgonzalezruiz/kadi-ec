package ec.kadi.api.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Por qué sube o baja el riesgo, en frases ya redactadas y ciertas. Agrupa las variables del
 * modelo por tema (casos, brotes, vecinas, clima, época) y suma sus aportes, para no repetir
 * lo mismo varias veces ni dejar que el modelo de lenguaje interprete cifras sueltas.
 *
 * <p>La densidad de población no se menciona: no cambia de una semana a otra.
 */
public final class Razones {

    private enum Tema { CASOS, BROTES, VECINAS, CLIMA, EPOCA }

    private record Razon(String frase, double aporte) {
    }

    /** Aporte (en log-odds) por debajo del cual un tema no merece mencionarse. */
    private static final double MINIMO = 0.05;
    private static final int SEMANAS_TOPE = 52;
    private static final String GALAPAGOS = "20";

    private Razones() {
    }

    /** Las {@code n} razones que más suben el riesgo, de mayor a menor. */
    public static List<String> suben(Explicacion e, int n) {
        return de(e).stream().filter(r -> r.aporte() > 0)
                .sorted(Comparator.comparingDouble(Razon::aporte).reversed()).limit(n).map(Razon::frase).toList();
    }

    /** Las {@code n} razones que más lo bajan, de mayor a menor. */
    public static List<String> bajan(Explicacion e, int n) {
        return de(e).stream().filter(r -> r.aporte() < 0)
                .sorted(Comparator.comparingDouble(Razon::aporte)).limit(n).map(Razon::frase).toList();
    }

    private static List<Razon> de(Explicacion e) {
        Map<String, Double> valores = new HashMap<>();
        Map<Tema, Double> aportes = new EnumMap<>(Tema.class);
        for (ModeloLineal.Aporte a : e.aportes()) {
            valores.put(a.variable(), a.valor());
            Tema tema = tema(a.variable());
            if (tema != null) {
                aportes.merge(tema, a.aporte(), Double::sum);
            }
        }
        List<Razon> razones = new ArrayList<>();
        aportes.forEach((tema, aporte) -> {
            if (Math.abs(aporte) < MINIMO) {
                return;
            }
            boolean sube = aporte > 0;
            String frase = switch (tema) {
                case CASOS -> casos(valores, sube);
                case BROTES -> brotes(valores, sube);
                case VECINAS -> vecinas(e.codProvincia(), valores.get("vecinos_tasa_lag1"), sube);
                case CLIMA -> "el clima de las últimas semanas " + (sube ? "suma" : "resta") + " algo de riesgo";
                case EPOCA -> sube ? "es la época del año en que suelen subir los casos"
                        : "no es la época del año en que suelen subir los casos";
            };
            if (!frase.isEmpty()) {
                razones.add(new Razon(frase, aporte));
            }
        });
        return razones;
    }

    private static Tema tema(String variable) {
        if (variable.endsWith("_semana")) {
            return Tema.EPOCA;
        }
        if (variable.startsWith("brote") || variable.startsWith("semanas_desde_brote")) {
            return Tema.BROTES;
        }
        if (variable.startsWith("vecinos")) {
            return Tema.VECINAS;
        }
        if (variable.startsWith("casos") || variable.startsWith("log_casos") || variable.startsWith("tasa")
                || variable.startsWith("razon") || variable.startsWith("tendencia")) {
            return Tema.CASOS;
        }
        if (variable.startsWith("lluvia") || variable.startsWith("agua") || variable.startsWith("temp_")
                || variable.startsWith("humedad")) {
            return Tema.CLIMA;
        }
        return null;
    }

    private static String casos(Map<String, Double> v, boolean sube) {
        Double casos = v.get("casos");
        if (casos == null) {
            return "";
        }
        if (casos < 0.5) {
            Double antes = v.get("casos_lag1");
            if (!sube) {
                return "no hubo casos en la última semana con datos";
            }
            return antes == null || antes < 0.5 ? "" : "hubo " + enCasos(antes) + " en la penúltima semana con datos";
        }
        String frase = "hubo " + enCasos(casos) + " en la última semana con datos";
        Double brote = v.get("brote");
        if (brote == null) {
            return frase;
        }
        if (brote < 0.5) {
            return frase + ", sin llegar a ser un brote";
        }
        Double razon = v.get("razon_umbral");
        if (razon == null || razon <= 0) {
            return frase + ", más de lo normal para la época";
        }
        // razon_umbral = casos / (canal endémico + 1): de ahí sale el máximo normal de la época
        long maximo = (long) Math.floor(casos / razon - 1 + 0.005);
        return frase + (maximo <= 0 ? ", cuando lo normal para la época es que no haya ninguno"
                : ", cuando el máximo normal para la época es " + maximo);
    }

    private static String enCasos(double casos) {
        String n = TextoExplicacion.cifra(casos);
        return n + (n.equals("1") ? " caso" : " casos");
    }

    private static String brotes(Map<String, Double> v, boolean sube) {
        Double brote = v.get("brote");
        Double semanas = v.get("semanas_desde_brote");
        if (brote != null && brote >= 0.5) {
            return sube ? "ya hay un brote en curso" : "";
        }
        if (semanas == null) {
            return "";
        }
        long n = Math.round(semanas);
        if (n >= SEMANAS_TOPE) {
            return sube ? "" : "hace un año o más que no hay un brote";
        }
        return n == 1 ? "hubo un brote en la penúltima semana con datos" : "el último brote fue hace " + n + " semanas";
    }

    private static String vecinas(String codProvincia, Double tasa, boolean sube) {
        if (GALAPAGOS.equals(codProvincia) || tasa == null) {
            return "";
        }
        if (sube) {
            return "hay bastantes casos en las provincias vecinas";
        }
        return tasa < 0.005 ? "no hubo casos en las provincias vecinas" : "hay pocos casos en las provincias vecinas";
    }
}
