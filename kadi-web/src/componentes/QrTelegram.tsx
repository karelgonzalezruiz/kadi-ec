import { QR_TELEGRAM } from './codigoQrTelegram'

/** QR del bot de Telegram, para abrirlo en el teléfono desde la computadora (negro sobre blanco, con margen, para que se lea). */
export function QrTelegram({ className = '' }: { className?: string }) {
  const margen = 3
  const lado = QR_TELEGRAM.lado + margen * 2
  return (
    <svg viewBox={`${-margen} ${-margen} ${lado} ${lado}`} role="img" aria-label="Código QR del bot de Telegram de KADI"
      shapeRendering="crispEdges" className={`rounded-[0.6rem] bg-white ${className}`}>
      <path d={QR_TELEGRAM.d} fill="#000" />
    </svg>
  )
}
