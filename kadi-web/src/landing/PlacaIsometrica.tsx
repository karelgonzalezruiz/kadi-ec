import type { ReactNode } from 'react'
import { FASES } from './contenidoFases'
import { DetallePlaca } from './DetallePlaca'
import { LOGOS } from './logos'

/** Lado de la placa en su propio plano y grosor visible. */
export const LADO = 260
const GROSOR = 10
const C = Math.cos(Math.PI / 6)
const S = 0.5

/** Del plano de la placa (u, v ∈ [0, LADO]) a la pantalla, con el centro de la cara superior en (0, 0). */
export function aPantalla(u: number, v: number): [number, number] {
  return [C * u - C * v, S * u + S * v - LADO * S]
}

/** Lado de cada logo impreso y dónde va su centro, en el plano de la placa: el primero a la izquierda, el segundo a la derecha. */
const LOGO = 66
const SITIOS: [number, number][] = [[78, 160], [160, 78]]

/** Punto de cada logo donde termina la línea de su etiqueta: algo por encima de su centro, en el plano de la placa. */
export const ANCLAS: [number, number][] = SITIOS.map(([u, v]) => [u - LOGO * 0.2, v - LOGO * 0.2])

/** Una capa del sistema en perspectiva isométrica, con los logos de sus dos tecnologías y el grabado de su fase en la cara superior. */
export function PlacaIsometrica({ indice, activa, children }: { indice: number; activa: boolean; children?: ReactNode }) {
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
      {/* Todo lo que va impreso sobre la cara superior, en el plano de la placa */}
      <g transform={`matrix(${C} ${S} ${-C} ${S} 0 ${-LADO * S})`}>
        <rect x="16" y="16" width={LADO - 32} height={LADO - 32} rx="6" fill="none" stroke="currentColor" strokeOpacity=".3" vectorEffect="non-scaling-stroke" />
        <DetallePlaca indice={indice} activa={activa} />
        {FASES[indice].tecnologias.map((t, k) => (
          // Girado -45° en el plano: en pantalla el logo queda derecho, de frente a quien mira, como apoyado en una mesa.
          <g key={t.nombre} transform={`translate(${SITIOS[k][0]},${SITIOS[k][1]}) rotate(-45) scale(${LOGO / 24}) translate(-12,-12)`}>
            <path d={LOGOS[t.logo]} fill="currentColor" fillOpacity=".92" />
          </g>
        ))}
      </g>
      {children}
    </g>
  )
}
