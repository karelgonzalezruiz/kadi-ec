package ec.kadi.api.dominio.puertos.salida;

import ec.kadi.api.dominio.Boletin;

/** Compone el boletín en PDF (puerto de salida). */
public interface GeneradorPdf {

    byte[] boletin(Boletin boletin);
}
