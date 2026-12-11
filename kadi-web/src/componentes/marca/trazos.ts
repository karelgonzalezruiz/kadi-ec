// Trazos del logo de KADI (copiados de docs/brand/*.svg). Unidades: la barra de la K mide 30 × 100.

export const K_BARRA = 'M0,0 H30 V100 H0 Z'
/** Brazo de la K con la estela larga que cruza la palabra (logo completo). */
export const K_BRAZO_ESTELA = 'M36,30 C126,-14 300,-58 650,-50 C320,-46 146,4 70,50 L146,100 L110,100 L36,51.3 Z'
/** Brazo de la K corto (isotipo). */
export const K_BRAZO = 'M36,30 C96,-6 150,-36 232,-36 C160,-28 112,22 70,50 L146,100 L110,100 L36,51.3 Z'
export const LETRA_A = 'M243,0 L273,0 L330,100 L292,100 L258,40.4 L224,100 L186,100 Z'
export const LETRA_D = 'M370,0 H480 A30,30 0 0 1 510,30 V70 A30,30 0 0 1 480,100 H370 Z M400,17 V83 H480 V17 Z'
export const LETRA_I = 'M550,0 H580 V100 H550 Z'

export const TRAZOS_LOGO = [K_BARRA, K_BRAZO_ESTELA, LETRA_A, LETRA_D, LETRA_I]
export const TRAZOS_ISOTIPO = [K_BARRA, K_BRAZO]

/** Cajas ajustadas al dibujo (con 4 unidades de aire). */
export const CAJA_LOGO = '-4 -62 658 166'
export const CAJA_ISOTIPO = '-4 -40 240 144'

/** useId de React devuelve caracteres que no sirven dentro de url(#…). */
export const idSvg = (id: string) => 'k' + id.replace(/[^a-zA-Z0-9_-]/g, '')
