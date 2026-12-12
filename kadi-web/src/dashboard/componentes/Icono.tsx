/** Icono de trazo en una caja de 16 × 16. */
export function Icono({ d, className = 'size-4', grosor = 1.4 }: { d: string; className?: string; grosor?: number }) {
  return (
    <svg viewBox="0 0 16 16" className={className} fill="none" stroke="currentColor" strokeWidth={grosor}
      strokeLinecap="round" strokeLinejoin="round" aria-hidden>
      <path d={d} />
    </svg>
  )
}

export const ICONOS = {
  flecha: 'M5 11L11 5M6 5h5v5',
  descarga: 'M8 2.5v8M4.5 7 8 10.5 11.5 7M3 13.5h10',
  cerrar: 'M4 4l8 8M12 4l-8 8',
  enviar: 'M8 13V3M3.5 7.5 8 3l4.5 4.5',
  inicio: 'M10 3.5 5.5 8l4.5 4.5',
  telegram: 'M14 2.5 1.8 7.2l4.4 1.6M14 2.5l-2 11-5.8-4.7M14 2.5 6.2 8.8v4.2l2.4-2.5',
}
