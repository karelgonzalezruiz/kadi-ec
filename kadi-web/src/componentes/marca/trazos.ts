// Trazos del logo de KADI. El isotipo es la K tumbada: la barra queda arriba, fluida, como la línea
// ecuatorial, y los dos brazos bajan curvos desde un mismo vértice. Las letras miden 100 de alto.

/** Isotipo solo, en una caja de 120 × 80. */
export const TRAZOS_ISOTIPO = [
  'M0,13 C22,9 40,5 60,5 C82,5 102,4 120,2 C104,8 84,18 60,18 C40,18 20,16 0,15 Z',
  'M60,20 C48,36 26,58 2,78 H21 C36,62 52,42 60,20 Z',
  'M60,20 C68,42 84,62 99,78 H118 C94,58 72,36 60,20 Z',
]

/** Logo completo: el isotipo a 1,25 de escala y, a su derecha, la palabra KADI. */
export const TRAZOS_LOGO = [
  'M0,16.25 C27.5,11.25 50,6.25 75,6.25 C102.5,6.25 127.5,5 150,2.5 C130,10 105,22.5 75,22.5 C50,22.5 25,20 0,18.75 Z',
  'M75,25 C60,45 32.5,72.5 2.5,97.5 H26.25 C45,77.5 65,52.5 75,25 Z',
  'M75,25 C85,52.5 105,77.5 123.75,97.5 H147.5 C117.5,72.5 90,45 75,25 Z',
  // K: barra y chevrón separados
  'M184,0 H200 V100 H184 Z',
  'M210,50 L260,0 H283 L233,50 L283,100 H260 Z',
  // A sin travesaño
  'M306,100 L349,0 H371 L414,100 H396 L360,17 L324,100 Z',
  // D: barra y cuenco separados
  'M438,0 H454 V100 H438 Z',
  'M464,0 H488 A50,50 0 0 1 488,100 H464 V84 H488 A34,34 0 0 0 488,16 H464 Z',
  // I
  'M566,0 H582 V100 H566 Z',
]

/** Cajas ajustadas al dibujo. */
export const CAJA_LOGO = '0 0 582 100'
export const CAJA_ISOTIPO = '0 0 120 80'

/** useId de React devuelve caracteres que no sirven dentro de url(#…). */
export const idSvg = (id: string) => 'k' + id.replace(/[^a-zA-Z0-9_-]/g, '')
