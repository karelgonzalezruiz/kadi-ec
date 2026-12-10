package ec.kadi.api.dominio;

import java.util.List;

/** Enfermedades y horizontes de predicción que maneja KADI. */
public final class Enfermedades {

    public static final List<String> TODAS = List.of("dengue", "leptospirosis");
    public static final List<Integer> HORIZONTES = List.of(2, 3, 4);

    private Enfermedades() {
    }

    public static boolean esValida(String enfermedad) {
        return TODAS.contains(enfermedad);
    }

    public static boolean horizonteValido(int horizonte) {
        return HORIZONTES.contains(horizonte);
    }
}
