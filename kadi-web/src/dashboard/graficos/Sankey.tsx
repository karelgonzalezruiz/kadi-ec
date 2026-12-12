import { sankey, type SankeyLink, type SankeyNode, sankeyLinkHorizontal } from 'd3-sankey'
import { motion, useReducedMotion } from 'motion/react'
import { useMemo, useRef, useState } from 'react'
import { useTamano } from './util'

export interface NodoFlujo { id: string; nombre: string; color: string; columna: number; orden: number }
export interface EnlaceFlujo { origen: string; destino: string; valor: number }

type N = SankeyNode<NodoFlujo, EnlaceFlujo & { source: string; target: string; value: number }>
type E = SankeyLink<NodoFlujo, EnlaceFlujo & { source: string; target: string; value: number }>

interface Props {
  nodos: NodoFlujo[]
  enlaces: EnlaceFlujo[]
  /** Títulos de cada columna, arriba */
  columnas: string[]
  formato: (v: number) => string
  /** Frase del tooltip: «Costa → Dengue alto» */
  describir?: (origen: NodoFlujo, destino: NodoFlujo) => string
}

/** Partículas por enlace según su grosor (con un tope para no recargar). */
const particulas = (ancho: number) => Math.min(6, Math.max(1, Math.round(ancho / 9)))

/**
 * Sankey con flujos translúcidos teñidos del color del destino y partículas que viajan por ellos (offset-path).
 * Al pasar el mouse por un flujo o un nodo se resalta su recorrido y el resto se apaga.
 */
export function Sankey({ nodos, enlaces, columnas, formato, describir }: Props) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const [foco, setFoco] = useState<{ tipo: 'nodo' | 'enlace'; id: string } | null>(null)
  const [puntero, setPuntero] = useState<{ x: number; y: number; texto: string; valor: string } | null>(null)

  const grafo = useMemo(() => {
    if (!ancho || !alto) return null
    const conValor = enlaces.filter(e => e.valor > 0)
    const usados = new Set(conValor.flatMap(e => [e.origen, e.destino]))
    const layout = sankey<NodoFlujo, EnlaceFlujo & { source: string; target: string; value: number }>()
      .nodeId(n => n.id)
      .nodeWidth(10)
      .nodePadding(22)
      .nodeSort((a, b) => a.orden - b.orden)
      .linkSort(null)
      .extent([[0, 26], [ancho, alto - 4]])
    return layout({
      nodes: nodos.filter(n => usados.has(n.id)).map(n => ({ ...n })),
      links: conValor.map(e => ({ ...e, source: e.origen, target: e.destino, value: e.valor })),
    })
  }, [nodos, enlaces, ancho, alto])

  const camino = sankeyLinkHorizontal<NodoFlujo, EnlaceFlujo & { source: string; target: string; value: number }>()
  const idEnlace = (l: E) => `${(l.source as N).id}>${(l.target as N).id}`
  const enRecorrido = (l: E) => {
    if (!foco) return true
    if (foco.tipo === 'enlace') return idEnlace(l) === foco.id
    return (l.source as N).id === foco.id || (l.target as N).id === foco.id
  }
  const xColumna = grafo ? [...new Set(grafo.nodes.map(n => n.x0 ?? 0))].sort((a, b) => a - b) : []

  return (
    <div ref={caja} className="relative h-full min-h-[17rem] w-full" onPointerLeave={() => { setFoco(null); setPuntero(null) }}>
      {grafo && (
        <svg width={ancho} height={alto} className="block overflow-visible" role="img" aria-label="Diagrama de flujo de la población por región y nivel de riesgo">
          {columnas.map((c, i) => (
            <text key={c} x={i === 0 ? 0 : i === columnas.length - 1 ? ancho : (xColumna[i] ?? 0) + 5} y={10}
              textAnchor={i === 0 ? 'start' : i === columnas.length - 1 ? 'end' : 'middle'}
              className="mono fill-tinta-3 text-[10px] uppercase tracking-[0.08em]">{c}</text>
          ))}

          <g fill="none">
            {grafo.links.map((l, i) => {
              const d = camino(l) ?? ''
              const destino = l.target as N
              const ancho = Math.max(1, l.width ?? 1)
              const activo = enRecorrido(l)
              return (
                <g key={idEnlace(l)}>
                  <motion.path d={d} stroke={foco && activo ? destino.color : '#FFFFFF'} strokeWidth={ancho}
                    initial={reducido ? false : { pathLength: 0, opacity: 0 }}
                    animate={{ pathLength: 1, opacity: activo ? (foco ? 0.5 : 0.09) : 0.03 }}
                    transition={{ pathLength: { duration: 1.1, delay: i * 0.04, ease: [0.22, 1, 0.36, 1] }, opacity: { duration: 0.25 } }}
                    onPointerEnter={() => setFoco({ tipo: 'enlace', id: idEnlace(l) })}
                    onPointerMove={e => {
                      const r = caja.current?.getBoundingClientRect()
                      if (r) setPuntero({ x: e.clientX - r.left, y: e.clientY - r.top,
                        texto: describir ? describir(l.source as N, destino) : `${(l.source as N).nombre} → ${destino.nombre}`,
                        valor: formato(l.value) })
                    }}
                    className="cursor-pointer" />
                  {!reducido && activo && Array.from({ length: particulas(ancho) }, (_, k) => (
                    <circle key={k} r={1.6} fill={destino.color} className="pointer-events-none"
                      style={{
                        offsetPath: `path('${d}')`,
                        offsetRotate: '0deg',
                        animation: `viaja-flujo ${5 + (k % 3)}s linear ${-(k * 1.9 + i * 0.7)}s infinite`,
                        translate: `0 ${((k * 37) % 100 / 100 - 0.5) * ancho * 0.7}px`,
                        opacity: 0.9,
                      } as React.CSSProperties} />
                  ))}
                </g>
              )
            })}
          </g>

          {grafo.nodes.map(n => {
            const x0 = n.x0 ?? 0, x1 = n.x1 ?? 0, y0 = n.y0 ?? 0, y1 = n.y1 ?? 0
            const izquierda = x0 < ancho / 2
            const apagado = foco?.tipo === 'nodo' && foco.id !== n.id
            const chico = y1 - y0 < 26
            return (
              <g key={n.id} className="cursor-pointer" onPointerEnter={() => { setFoco({ tipo: 'nodo', id: n.id }); setPuntero(null) }}
                opacity={apagado ? 0.45 : 1} style={{ transition: 'opacity 200ms' }}>
                <rect x={x0} y={y0} width={x1 - x0} height={Math.max(2, y1 - y0)} rx={3} fill={n.color}
                  style={{ filter: `drop-shadow(0 0 8px ${n.color}55)` }} />
                {chico ? (
                  <text x={izquierda ? x1 + 8 : x0 - 8} y={(y0 + y1) / 2} dy="0.35em" textAnchor={izquierda ? 'start' : 'end'} className="fill-tinta text-[11px]">
                    {n.nombre} <tspan className="fill-tinta-3 mono text-[10px]">{formato(n.value ?? 0)}</tspan>
                  </text>
                ) : (
                  <>
                    <text x={izquierda ? x1 + 8 : x0 - 8} y={(y0 + y1) / 2} dy="-0.15em" textAnchor={izquierda ? 'start' : 'end'}
                      className="fill-tinta text-[11.5px]">{n.nombre}</text>
                    <text x={izquierda ? x1 + 8 : x0 - 8} y={(y0 + y1) / 2} dy="1.05em" textAnchor={izquierda ? 'start' : 'end'}
                      className="mono fill-tinta-3 text-[10px]">{formato(n.value ?? 0)}</text>
                  </>
                )}
              </g>
            )
          })}
        </svg>
      )}

      {puntero && foco?.tipo === 'enlace' && (
        <div className="vidrio-denso pointer-events-none absolute z-10 rounded-[0.7rem] px-3 py-2"
          style={{ left: Math.min(puntero.x + 14, ancho - 200), top: Math.max(0, puntero.y - 56) }}>
          <p className="text-[0.74rem] text-tinta-2">{puntero.texto}</p>
          <p className="cifra text-[0.9rem] text-tinta">{puntero.valor}</p>
        </div>
      )}
    </div>
  )
}
