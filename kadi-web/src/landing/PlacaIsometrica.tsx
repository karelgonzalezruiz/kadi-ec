import type { ReactNode } from 'react'

/** Lado de la placa en su propio plano y grosor visible. */
export const LADO = 260
const GROSOR = 10
const C = Math.cos(Math.PI / 6)
const S = 0.5

/** Del plano de la placa (u, v ∈ [0, LADO]) a la pantalla, con el centro de la cara superior en (0, 0). */
export function aPantalla(u: number, v: number): [number, number] {
  return [C * u - C * v, S * u + S * v - LADO * S]
}

const LINEA = { fill: 'none', stroke: 'currentColor', vectorEffect: 'non-scaling-stroke' as const }

function Hojas() {
  return (
    <g {...LINEA} strokeWidth="1.2">
      {[0, 1, 2].map(i => (
        <g key={i} transform={`translate(${36 + i * 26},${40 + i * 22})`}>
          <rect width="70" height="92" fill="#141414" />
          {[16, 28, 40, 52, 64].map(y => <line key={y} x1="10" x2={y === 64 ? 40 : 60} y1={y} y2={y} />)}
        </g>
      ))}
      <g transform="translate(196,74)">
        <rect x="-10" y="-8" width="20" height="16" />
        <rect x="-38" y="-5" width="24" height="10" />
        <rect x="14" y="-5" width="24" height="10" />
      </g>
      {[24, 40, 56].map(r => <path key={r} d={`M${196 - r * 0.7},${150 + r * 0.7} A${r},${r} 0 0 1 ${196 + r * 0.7},${150 + r * 0.7}`} transform="translate(0,40)" />)}
    </g>
  )
}

function Bloques() {
  const llenos = [2, 7, 9, 14, 15, 20, 22, 27]
  return (
    <g strokeWidth="1.1">
      {Array.from({ length: 30 }, (_, i) => {
        const col = i % 6
        const fila = Math.floor(i / 6)
        return (
          <rect key={i} x={36 + col * 32} y={44 + fila * 36} width="24" height="26" stroke="currentColor" vectorEffect="non-scaling-stroke"
            fill={llenos.includes(i) ? 'currentColor' : 'none'} fillOpacity={llenos.includes(i) ? 0.55 : 0} />
        )
      })}
    </g>
  )
}

function Curva() {
  return (
    <g {...LINEA} strokeWidth="1.2">
      <path d="M44,40 V220 H224" />
      <path d="M44,220 L224,40" strokeDasharray="4 5" strokeOpacity=".5" />
      <path d="M44,220 C52,110 96,58 224,44" strokeWidth="2" />
      {[60, 100, 140, 180].map(x => <line key={x} x1={x} x2={x} y1="220" y2="226" />)}
      <circle cx="78" cy="96" r="5" fill="currentColor" />
    </g>
  )
}

function Carriles({ activa }: { activa: boolean }) {
  return (
    <g strokeWidth="1.2">
      {[70, 130, 190].map((y, i) => (
        <g key={y}>
          <line x1="28" x2="232" y1={y} y2={y} stroke="currentColor" vectorEffect="non-scaling-stroke" strokeOpacity=".6" />
          {[0, 1].map(k => (
            <rect key={k} x={40 + k * 90 + i * 22} y={y - 9} width="30" height="18" fill="#141414" stroke="currentColor"
              vectorEffect="non-scaling-stroke"
              className={activa ? 'animate-[flujo_2.4s_linear_infinite]' : undefined} style={{ animationDelay: `${-(i * 0.6 + k * 1.2)}s` }} />
          ))}
          <path d={`M222,${y - 6} L232,${y} L222,${y + 6}`} fill="none" stroke="currentColor" vectorEffect="non-scaling-stroke" />
        </g>
      ))}
    </g>
  )
}

function Pantalla({ activa }: { activa: boolean }) {
  return (
    <g strokeWidth="1.2">
      <rect x="30" y="36" width="200" height="140" rx="6" fill="none" stroke="currentColor" vectorEffect="non-scaling-stroke" />
      {Array.from({ length: 48 }, (_, i) => (
        <circle key={i} cx={52 + (i % 8) * 14} cy={58 + Math.floor(i / 8) * 18} r="3.4"
          fill={activa && [18, 19, 26, 27].includes(i) ? 'var(--color-riesgo-alto)' : 'currentColor'}
          fillOpacity={activa && [18, 19, 26, 27].includes(i) ? 1 : 0.55} />
      ))}
      <rect x="166" y="150" width="78" height="46" rx="8" fill="#141414" stroke="currentColor" vectorEffect="non-scaling-stroke" />
      {[166, 178].map(y => <line key={y} x1="178" x2={y === 178 ? 214 : 232} y1={y} y2={y} stroke="currentColor" vectorEffect="non-scaling-stroke" />)}
    </g>
  )
}

const DIBUJOS = [Hojas, Bloques, Curva, Carriles, Pantalla]

/** Una capa del sistema en perspectiva isométrica, con su dibujo sobre la cara superior. */
export function PlacaIsometrica({ indice, activa, children }: { indice: number; activa: boolean; children?: ReactNode }) {
  const Dibujo = DIBUJOS[indice]
  const arriba = aPantalla(0, 0)
  const derecha = aPantalla(LADO, 0)
  const abajo = aPantalla(LADO, LADO)
  const izquierda = aPantalla(0, LADO)
  const cara = [arriba, derecha, abajo, izquierda].map(p => p.join(',')).join(' ')
  const bajar = ([x, y]: [number, number]) => `${x},${y + GROSOR}`
  const trazo = activa ? 'rgb(255 255 255 / 0.9)' : 'rgb(255 255 255 / 0.22)'
  return (
    <g style={{ color: activa ? '#FFFFFF' : 'rgb(255 255 255 / 0.2)', transition: 'color 500ms' }}>
      <polygon points={`${izquierda.join(',')} ${abajo.join(',')} ${bajar(abajo)} ${bajar(izquierda)}`} fill="#0E0E0E" stroke={trazo} strokeWidth="1" style={{ transition: 'stroke 500ms' }} />
      <polygon points={`${abajo.join(',')} ${derecha.join(',')} ${bajar(derecha)} ${bajar(abajo)}`} fill="#121212" stroke={trazo} strokeWidth="1" style={{ transition: 'stroke 500ms' }} />
      <polygon points={cara} fill={activa ? '#1C1C1C' : '#141414'} stroke={trazo} strokeWidth="1" style={{ transition: 'fill 500ms, stroke 500ms, filter 500ms', filter: activa ? 'drop-shadow(0 0 18px rgb(255 255 255 / 0.18))' : 'none' }} />
      <g transform={`matrix(${C} ${S} ${-C} ${S} 0 ${-LADO * S})`}>
        <Dibujo activa={activa} />
      </g>
      {children}
    </g>
  )
}
