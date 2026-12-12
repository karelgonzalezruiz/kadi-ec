import type { ReactNode } from 'react'
import { type Logo, LOGOS } from './logos'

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
const TRAZO = { stroke: 'currentColor', vectorEffect: 'non-scaling-stroke' as const }

/** Un logo de 24 × 24 impreso sobre la placa, centrado en (x, y) con el lado indicado. */
function Sello({ logo, x, y, lado }: { logo: Logo; x: number; y: number; lado: number }) {
  return (
    <g transform={`translate(${x - lado / 2},${y - lado / 2}) scale(${lado / 24})`}>
      <path d={LOGOS[logo]} fill="currentColor" />
    </g>
  )
}

/**
 * Dónde está, en el plano de cada placa, la pieza que representa a cada tecnología (mismo orden que
 * FASES[i].tecnologias). De ahí salen las líneas hacia las etiquetas.
 */
export const ANCLAS: [number, number][][] = [
  [[123, 130], [203, 188]],
  [[86, 125], [204, 125]],
  [[62, 80], [175, 189]],
  [[92, 130], [208, 130]],
  [[80, 197], [186, 195]],
]

// 01 · Las gacetas en PDF y el logo de Earth Engine
function Hojas() {
  return (
    <g>
      <g {...LINEA} strokeWidth="1.2">
        {[0, 1, 2].map(i => (
          <g key={i} transform={`translate(${36 + i * 26},${40 + i * 22})`}>
            <rect width="70" height="92" fill="#141414" />
            {[16, 28, 40, 52, 64].map(y => <line key={y} x1="10" x2={y === 64 ? 40 : 60} y1={y} y2={y} />)}
          </g>
        ))}
      </g>
      <Sello logo="earthEngine" x={203} y={188} lado={66} />
    </g>
  )
}

// 02 · Los bloques de HDFS y el nodo de Spark que los procesa
function Bloques() {
  const llenos = [1, 6, 9, 10, 14, 19]
  return (
    <g strokeWidth="1.1">
      {Array.from({ length: 20 }, (_, i) => {
        const col = i % 4
        const fila = Math.floor(i / 4)
        return (
          <rect key={i} x={30 + col * 30} y={40 + fila * 36} width="22" height="26" {...TRAZO}
            fill={llenos.includes(i) ? 'currentColor' : 'none'} fillOpacity={llenos.includes(i) ? 0.55 : 0} />
        )
      })}
      {[76, 125, 174].map(y => <path key={y} d={`M150,${y} C166,${y} 160,125 172,125`} {...LINEA} strokeOpacity=".6" />)}
      <circle cx="204" cy="125" r="32" fill="#141414" {...TRAZO} />
      <Sello logo="spark" x={204} y={125} lado={36} />
    </g>
  )
}

// 03 · La curva del modelo y las versiones registradas en MLflow
function Curva() {
  return (
    <g {...LINEA} strokeWidth="1.2">
      <path d="M36,28 V156 H178" />
      <path d="M36,156 L178,30" strokeDasharray="4 5" strokeOpacity=".5" />
      <path d="M36,156 C42,84 82,40 178,34" strokeWidth="2" />
      {[64, 92, 120, 148].map(x => <line key={x} x1={x} x2={x} y1="156" y2="162" />)}
      <circle cx="62" cy="80" r="5" fill="currentColor" />
      {[182, 204, 226].map((y, i) => (
        <g key={y}>
          <rect x="118" y={y - 7} width="114" height="15" rx="4" fill={i === 0 ? 'currentColor' : '#141414'} fillOpacity={i === 0 ? 0.2 : 1} />
          <line x1="146" x2={i === 0 ? 214 : 196} y1={y + 0.5} y2={y + 0.5} strokeOpacity=".7" />
        </g>
      ))}
      <path d="M124,189 l4,4 l7,-8" strokeWidth="1.6" />
    </g>
  )
}

// 04 · Los mensajes que viajan por Kafka y el nodo de streaming que los recibe
function Carriles({ activa }: { activa: boolean }) {
  return (
    <g strokeWidth="1.2">
      {[70, 130, 190].map((y, i) => (
        <g key={y}>
          <line x1="24" x2="150" y1={y} y2={y} {...TRAZO} strokeOpacity=".6" />
          <path d={`M150,${y} C166,${y} 166,130 178,130`} {...LINEA} strokeOpacity=".6" />
          {[0, 1].map(k => (
            <rect key={k} x={36 + k * 50 + i * 12} y={y - 9} width="26" height="18" fill="#141414" {...TRAZO}
              className={activa ? 'animate-[flujo_2.4s_linear_infinite]' : undefined} style={{ animationDelay: `${-(i * 0.6 + k * 1.2)}s` }} />
          ))}
        </g>
      ))}
      <circle cx="208" cy="130" r="30" fill="#141414" {...TRAZO} />
      <circle cx="208" cy="130" r="16" {...LINEA} strokeOpacity=".6" />
      <circle cx="208" cy="130" r="5" fill="currentColor" className={activa ? 'motion-safe:animate-pulse' : undefined} />
    </g>
  )
}

// 05 · El dashboard, la base de datos y el chat
function Pantalla({ activa }: { activa: boolean }) {
  return (
    <g strokeWidth="1.2">
      <rect x="30" y="24" width="200" height="120" rx="6" fill="none" {...TRAZO} />
      {Array.from({ length: 36 }, (_, i) => {
        const roja = activa && [12, 13, 21, 22].includes(i)
        return (
          <circle key={i} cx={52 + (i % 9) * 20} cy={46 + Math.floor(i / 9) * 24} r="3.4"
            fill={roja ? 'var(--color-riesgo-alto)' : 'currentColor'} fillOpacity={roja ? 1 : 0.55} />
        )
      })}
      <g {...LINEA}>
        <ellipse cx="80" cy="172" rx="36" ry="11" fill="#141414" />
        <path d="M44,172 V222 A36,11 0 0 0 116,222 V172" />
        <path d="M44,197 A36,11 0 0 0 116,197" strokeOpacity=".7" />
        <path d="M146,170 H226 A8,8 0 0 1 234,178 V208 A8,8 0 0 1 226,216 H162 L150,228 V216 A8,8 0 0 1 138,208 V178 A8,8 0 0 1 146,170 Z" fill="#141414" />
      </g>
      {[170, 186, 202].map(x => <circle key={x} cx={x} cy="193" r="3.2" fill="currentColor" />)}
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
