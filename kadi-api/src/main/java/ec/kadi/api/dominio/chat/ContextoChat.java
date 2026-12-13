package ec.kadi.api.dominio.chat;

import ec.kadi.api.dominio.Enfermedades;

/**
 * Lo que el usuario está mirando en el dashboard cuando pregunta: la enfermedad elegida y la
 * provincia seleccionada (código INEC). Cualquiera de los dos puede faltar; un valor inválido se descarta.
 */
public record ContextoChat(String enfermedad, String provincia) {

    public static final ContextoChat NINGUNO = new ContextoChat(null, null);

    public ContextoChat {
        enfermedad = enfermedad != null && Enfermedades.esValida(enfermedad.strip().toLowerCase())
                ? enfermedad.strip().toLowerCase() : null;
        provincia = provincia != null && provincia.strip().matches("\\d{2}") ? provincia.strip() : null;
    }
}
