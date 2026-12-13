import { useId } from 'react'
import { idSvg, TRAZOS_ISOTIPO, TRAZOS_LOGO } from './trazos'

// Hoja A4 en puntos, las mismas medidas que la carátula del PDF (BoletinPdf.caratula, en kadi-api).
const ANCHO = 595.28
const ALTO = 841.89
const MARGEN = 48
const ESCALA_K = (ANCHO - 2 * MARGEN) / 120
const TITULO = 68

interface Props {
  /** Tres líneas; la última va en gris, como en el titular del inicio */
  titulo: [string, string, string]
  /** Arriba a la derecha */
  numero?: string
  /** Bajo el título, en blanco */
  dato?: string
  /** Última línea, en gris */
  detalle: string
  /** Si hay algo que aclarar, otra línea gris; las de arriba suben para conservar el margen */
  aviso?: string
  /** Solo el contorno de la K, para distinguir un documento de otro */
  contorno?: boolean
  className?: string
}

/** Carátula de los documentos de KADI: hoja negra, la K a todo el ancho y el título. */
export function Caratula({ titulo, numero, dato, detalle, aviso, contorno = false, className = '' }: Props) {
  const id = idSvg(useId())
  const pintura = contorno ? { fill: 'none', stroke: `url(#${id})`, strokeWidth: 0.35, strokeLinejoin: 'round' as const } : { fill: `url(#${id})` }
  return (
    <svg viewBox={`0 0 ${ANCHO} ${ALTO}`} role="img" aria-label={`Carátula: ${[...titulo, dato].filter(Boolean).join(' ')}`}
      className={`block bg-black ${className}`} style={{ fontFamily: 'var(--font-titular)' }}>
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="120" y2="80" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#FFFFFF" />
          <stop offset=".5" stopColor="#DADADA" />
          <stop offset="1" stopColor="#6E6E6E" />
        </linearGradient>
      </defs>
      <g transform={`translate(${MARGEN - 184 * 0.14},48) scale(0.14)`} fill="#FFFFFF">
        {TRAZOS_LOGO.slice(3).map(d => <path key={d} d={d} />)}
      </g>
      {numero && <text x={ANCHO - MARGEN} y="61" textAnchor="end" fontSize="14" fill="#A1A1A1">{numero}</text>}
      <g transform={`translate(${MARGEN},${126 - 2 * ESCALA_K}) scale(${ESCALA_K})`} {...pintura}>
        {TRAZOS_ISOTIPO.map(d => <path key={d} d={d} />)}
      </g>
      <g fontSize={TITULO} fontWeight="500" letterSpacing={-0.045 * TITULO}>
        {titulo.map((linea, i) => (
          <text key={linea} x={MARGEN - 4} y={572 + i * 66} fill={i === 2 ? '#A1A1A1' : '#FFFFFF'}>{linea}</text>
        ))}
      </g>
      {dato && <text x={MARGEN} y={aviso ? 752 : 772} fontSize="14" fill="#FFFFFF">{dato}</text>}
      <text x={MARGEN} y={aviso ? 772 : 792} fontSize="14" fill="#A1A1A1">{detalle}</text>
      {aviso && <text x={MARGEN} y="792" fontSize="14" fill="#A1A1A1">{aviso}</text>}
    </svg>
  )
}
