import { type GeoPermissibleObjects, geoArea, geoMercator, geoPath } from 'd3-geo'
import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useMemo, useRef, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import type { ProvinciasGeo, RiesgoProvincia } from '../datos/tipos'
import { ZONAS_NO_DELIMITADAS } from '../datos/zonas'
import { COLOR_NIVEL, NOMBRE_NIVEL, NOMBRE_REGION, useTamano } from './util'

type Rasgo = ProvinciasGeo['features'][number]

/** d3-geo espera los anillos exteriores en sentido horario; GeoJSON (RFC 7946) los trae al revés. */
function enSentidoD3(f: Rasgo): Rasgo {
  if (geoArea(f as unknown as GeoPermissibleObjects) <= 2 * Math.PI) return f
  const g = f.geometry
  const coordinates = g.type === 'Polygon'
    ? g.coordinates.map(a => [...a].reverse())
    : g.coordinates.map(p => p.map(a => [...a].reverse()))
  return { ...f, geometry: { ...g, coordinates } as Rasgo['geometry'] }
}

const GALAPAGOS = '20'

/** Suma a la provincia las zonas no delimitadas que se le asignan, para que el mapa no tenga huecos. */
function conZonas(f: Rasgo): Rasgo {
  const zonas = ZONAS_NO_DELIMITADAS.filter(z => z.cod_provincia === f.properties.cod_provincia)
  if (!zonas.length) return f
  const propias = f.geometry.type === 'Polygon' ? [f.geometry.coordinates] : f.geometry.coordinates
  const extra = zonas.map(z => {
    const r = enSentidoD3({ ...f, geometry: { type: 'Polygon', coordinates: [z.anillo] } } as Rasgo).geometry
    return (r.type === 'Polygon' ? r.coordinates : r.coordinates[0])
  })
  return { ...f, geometry: { type: 'MultiPolygon', coordinates: [...propias, ...extra] } as Rasgo['geometry'] }
}

interface Props {
  geo: ProvinciasGeo
  riesgo: RiesgoProvincia[]
  hover: string | null
  setHover: (cod: string | null) => void
  seleccion: string | null
  /** Clic en una provincia (null: volver al país completo) */
  alElegir: (cod: string | null) => void
  alAbrir: (cod: string) => void
  resaltadas: string[]
  /** Rótulo «Galápagos» sobre el recuadro de las islas (la landing lo omite) */
  rotuloIslas?: boolean
}

/**
 * Mapa real de las 24 provincias: el color dice el nivel y la intensidad la probabilidad. Al pasar el mouse muestra
 * un tooltip de cristal; al hacer clic se acerca a la provincia. Galápagos va en un recuadro arriba a la izquierda.
 */
export function MapaEcuador({ geo, riesgo, hover, setHover, seleccion, alElegir, alAbrir, resaltadas, rotuloIslas = true }: Props) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const [puntero, setPuntero] = useState<{ x: number; y: number } | null>(null)
  const recorte = `islas${useId().replace(/[^a-zA-Z0-9]/g, '')}`

  const porCod = useMemo(() => new Map(riesgo.map(r => [r.cod_provincia, r])), [riesgo])
  const rasgos = useMemo(() => geo.features.map(f => conZonas(enSentidoD3(f))), [geo])

  const dibujo = useMemo(() => {
    if (!ancho || !alto) return null
    const continente = rasgos.filter(f => f.properties.cod_provincia !== GALAPAGOS)
    const islas = rasgos.find(f => f.properties.cod_provincia === GALAPAGOS)
    const margen = 18
    const proyeccion = geoMercator().fitExtent(
      [[ancho * 0.2, margen], [ancho - margen, alto - margen]],
      { type: 'FeatureCollection', features: continente } as unknown as GeoPermissibleObjects)
    const camino = geoPath(proyeccion)
    const recuadro = { x: 14, y: 14, ancho: Math.max(150, ancho * 0.27), alto: Math.max(120, alto * 0.27) }
    // Encuadre de las islas principales (Darwin y Wolf, muy al norte, quedan recortadas)
    const proyIslas = islas && geoMercator().fitExtent(
      [[recuadro.x + 8, recuadro.y + 24], [recuadro.x + recuadro.ancho - 8, recuadro.y + recuadro.alto - 6]],
      { type: 'MultiPoint', coordinates: [[-91.7, -1.42], [-89.22, 0.62]] } as unknown as GeoPermissibleObjects)
    const caminoIslas = proyIslas ? geoPath(proyIslas) : null
    const formas = rasgos.map(f => {
      const esIsla = f.properties.cod_provincia === GALAPAGOS
      const c = esIsla ? caminoIslas : camino
      const g = f as unknown as GeoPermissibleObjects
      return { f, esIsla, d: c?.(g) ?? '', limites: c?.bounds(g) ?? [[0, 0], [0, 0]] }
    })
    return { formas, recuadro }
  }, [rasgos, ancho, alto])

  // Acercamiento a la provincia elegida (Galápagos ya está ampliada en su recuadro)
  const zoom = useMemo(() => {
    const forma = dibujo?.formas.find(x => x.f.properties.cod_provincia === seleccion)
    if (!forma || forma.esIsla) return { x: 0, y: 0, scale: 1 }
    const [[x0, y0], [x1, y1]] = forma.limites
    const k = Math.min(5, 0.55 / Math.max((x1 - x0) / ancho, (y1 - y0) / alto))
    return { x: ancho / 2 - k * (x0 + x1) / 2, y: alto / 2 - k * (y0 + y1) / 2, scale: k }
  }, [dibujo, seleccion, ancho, alto])

  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setPuntero({ x: e.clientX - r.left, y: e.clientY - r.top })
  }

  const enfocada = hover ? porCod.get(hover) : undefined
  const elegida = seleccion ? porCod.get(seleccion) : undefined

  const pintar = (esIsla: boolean) => dibujo?.formas.filter(x => x.esIsla === esIsla).map(({ f, d }, i) => {
    const cod = f.properties.cod_provincia
    const r = porCod.get(cod)
    const color = r ? COLOR_NIVEL[r.nivel] : '#333'
    const activa = hover === cod || seleccion === cod
    const resaltada = resaltadas.includes(cod)
    return (
      <motion.path key={cod} d={d} role="button" tabIndex={0} aria-label={r ? `${r.provincia}: ${porcentaje(r.probabilidad)}, riesgo ${r.nivel}` : f.properties.provincia}
        fill={color} stroke={activa || resaltada ? '#fff' : '#000'} strokeWidth={activa ? 2 : resaltada ? 1.6 : 1}
        vectorEffect="non-scaling-stroke" strokeLinejoin="round"
        className={`cursor-pointer outline-none transition-[stroke,stroke-width] duration-200 ${resaltada ? 'motion-safe:animate-pulse' : ''}`}
        initial={reducido ? false : { opacity: 0 }}
        animate={{ opacity: 1, fillOpacity: 1 }}
        style={activa ? { filter: `drop-shadow(0 0 14px ${color}aa)` } : undefined}
        transition={{ opacity: { duration: 0.5, delay: reducido ? 0 : 0.15 + i * 0.025 }, fillOpacity: { duration: 0.25 } }}
        onPointerEnter={() => setHover(cod)} onPointerLeave={() => setHover(null)}
        onFocus={() => setHover(cod)} onBlur={() => setHover(null)}
        onClick={() => alElegir(seleccion === cod ? null : cod)}
        onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); alElegir(seleccion === cod ? null : cod) } }} />
    )
  })

  // Contorno completo de la provincia activa y de las resaltadas, dibujado encima de todas: si no, las vecinas
  // (pintadas después) tapan los tramos de borde que comparten y la provincia queda con el contorno a medias.
  const contorno = (esIsla: boolean) => dibujo?.formas
    .filter(x => x.esIsla === esIsla)
    .map(({ f, d }) => {
      const cod = f.properties.cod_provincia
      const activa = hover === cod || seleccion === cod
      if (!activa && !resaltadas.includes(cod)) return null
      return (
        <path key={cod} d={d} fill="none" stroke="#fff" strokeWidth={activa ? 2 : 1.6} vectorEffect="non-scaling-stroke"
          strokeLinejoin="round" pointerEvents="none" className={!activa ? 'motion-safe:animate-pulse' : undefined} />
      )
    })

  return (
    <div ref={caja} className="relative h-full min-h-[22rem] w-full overflow-hidden rounded-[1rem]" onPointerMove={mover} onPointerLeave={() => setPuntero(null)}>
      {/* Retícula muy tenue, como un mapa náutico */}
      <div aria-hidden className="absolute inset-0 bg-[linear-gradient(rgb(255_255_255/0.035)_1px,transparent_1px),linear-gradient(90deg,rgb(255_255_255/0.035)_1px,transparent_1px)] bg-[size:3rem_3rem] [mask-image:radial-gradient(ellipse_at_60%_50%,#000_30%,transparent_75%)]" />
      {dibujo && (
        <svg width={ancho} height={alto} className="relative block" role="group" aria-label="Mapa de riesgo por provincia">
          <motion.g style={{ originX: 0, originY: 0 }} animate={zoom} transition={reducido ? { duration: 0 } : { type: 'spring', duration: 0.9, bounce: 0.1 }}>
            {pintar(false)}
            {contorno(false)}
          </motion.g>
          <g>
            <rect x={dibujo.recuadro.x} y={dibujo.recuadro.y} width={dibujo.recuadro.ancho} height={dibujo.recuadro.alto} rx={12}
              fill="rgb(255 255 255 / 0.025)" stroke="rgb(255 255 255 / 0.1)" />
            {rotuloIslas && (
              <text x={dibujo.recuadro.x + 12} y={dibujo.recuadro.y + 15} className="mono fill-tinta-3 text-[10px] uppercase tracking-[0.08em]">
                Galápagos
              </text>
            )}
            <clipPath id={recorte}>
              <rect x={dibujo.recuadro.x} y={dibujo.recuadro.y} width={dibujo.recuadro.ancho} height={dibujo.recuadro.alto} rx={12} />
            </clipPath>
            <g clipPath={`url(#${recorte})`}>{pintar(true)}{contorno(true)}</g>
          </g>
        </svg>
      )}

      {/* Volver al país completo */}
      <AnimatePresence>
        {elegida && zoom.scale > 1 && (
          <motion.button type="button" onClick={() => alElegir(null)} initial={{ opacity: 0, y: -4 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -4 }}
            className="vidrio absolute right-3 top-3 rounded-full px-3.5 py-1.5 text-[0.74rem] text-tinta">
            Ver todo el país
          </motion.button>
        )}
      </AnimatePresence>

      {/* Ficha corta de la provincia elegida */}
      <AnimatePresence>
        {elegida && (
          <motion.div key={elegida.cod_provincia} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: 8 }}
            transition={{ duration: 0.25 }} className="vidrio-denso absolute bottom-3 left-3 w-[18rem] rounded-[1rem] p-4">
            <div className="flex items-center justify-between gap-2">
              <p className="truncate text-[0.95rem] font-medium">{elegida.provincia}</p>
              <span className="mono rounded-full px-2 py-0.5 text-[0.66rem]" style={{ color: COLOR_NIVEL[elegida.nivel], background: `${COLOR_NIVEL[elegida.nivel]}1f` }}>
                {NOMBRE_NIVEL[elegida.nivel]}
              </span>
            </div>
            <p className="cifra mt-2 text-[1.8rem] leading-none tracking-[-0.04em]">{porcentaje(elegida.probabilidad)}</p>
            <p className="mt-1 text-[0.72rem] text-tinta-3">probabilidad de brote a {elegida.horizonte} semanas</p>
            <div className="mt-3 flex gap-4 text-[0.72rem] text-tinta-2">
              <span><span className="cifra text-tinta">{numero(elegida.casos)}</span> casos esta semana</span>
              <span><span className="cifra text-tinta">{numero(elegida.tasa100k, 1)}</span> por 100 mil</span>
            </div>
            <button type="button" onClick={() => alAbrir(elegida.cod_provincia)}
              className="mt-3.5 flex w-full items-center justify-center gap-1.5 rounded-full bg-tinta py-2 text-[0.76rem] font-medium text-negro transition-transform hover:-translate-y-px">
              Abrir la ficha de la provincia ↗
            </button>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Tooltip que sigue al cursor */}
      {enfocada && puntero && (
        <div className="vidrio-denso pointer-events-none absolute z-10 min-w-[11rem] rounded-[0.8rem] px-3.5 py-2.5"
          style={{ left: Math.min(puntero.x + 16, ancho - 190), top: Math.max(8, puntero.y - 84) }}>
          <p className="text-[0.82rem] font-medium">{enfocada.provincia}</p>
          <p className="text-[0.68rem] text-tinta-3">{NOMBRE_REGION[enfocada.region] ?? enfocada.region}</p>
          <div className="mt-2 flex items-center gap-2">
            <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[enfocada.nivel] }} />
            <span className="cifra text-[0.95rem]">{porcentaje(enfocada.probabilidad)}</span>
            <span className="text-[0.7rem] text-tinta-3">riesgo {enfocada.nivel}</span>
          </div>
          <p className="mt-1 text-[0.7rem] text-tinta-3"><span className="cifra text-tinta-2">{numero(enfocada.casos)}</span> casos esta semana</p>
        </div>
      )}
    </div>
  )
}
