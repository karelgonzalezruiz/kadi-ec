import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { Segmentado } from '../componentes/Segmentado'
import { SelectorProvincia } from '../componentes/SelectorProvincia'
import { Detalle, ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { TextoRico } from '../componentes/texto'
import { pedirJson, useConsulta } from '../datos/consulta'
import { casosReales, type EscenarioCasos, simularCasos } from '../datos/simularCasos'
import type { Explicacion, Nivel, Simulacion, TextoExplicacion } from '../datos/tipos'
import { useTablero } from '../estado'
import { COLOR_NIVEL } from '../graficos/util'

interface Escenario { lluvia: number; agua: number | null; temperatura: number; humedad: number }

function Deslizador({ etiqueta, valor, min, max, paso, formato, alCambiar }: {
  etiqueta: string; valor: number; min: number; max: number; paso: number; formato: (v: number) => string; alCambiar: (v: number) => void
}) {
  return (
    <label className="flex flex-col gap-2">
      <span className="flex items-baseline justify-between text-[0.8rem]">
        <span className="text-tinta-2">{etiqueta}</span>
        <span className="cifra text-tinta">{formato(valor)}</span>
      </span>
      <input type="range" className="deslizador" min={min} max={max} step={paso} value={valor} onChange={e => alCambiar(Number(e.target.value))}
        style={{ '--lleno': `${((valor - min) / (max - min)) * 100}%` } as React.CSSProperties} />
    </label>
  )
}

const PRESETS: Preset<Escenario>[] = [
  { valor: 'real', texto: 'Clima real', esc: { lluvia: 1, agua: null, temperatura: 0, humedad: 0 }, detalle: 'El clima que midieron los satélites y las estaciones' },
  { valor: 'lluvias', texto: 'Lluvias fuertes', esc: { lluvia: 3, agua: null, temperatura: 0, humedad: 10 }, detalle: 'El triple de lluvia y 10 puntos más de humedad' },
  { valor: 'inundacion', texto: 'Inundación', esc: { lluvia: 3, agua: 20, temperatura: 0, humedad: 10 }, detalle: 'El triple de lluvia y 20 % del suelo bajo agua' },
  { valor: 'calor', texto: 'Ola de calor', esc: { lluvia: 1, agua: null, temperatura: 3, humedad: 0 }, detalle: '3 °C más que lo medido' },
  { valor: 'sequia', texto: 'Sequía', esc: { lluvia: 0.2, agua: 0, temperatura: 1, humedad: -15 }, detalle: 'Una quinta parte de la lluvia y sin agua estancada' },
]
const igual = (a: Escenario, b: Escenario) => a.lluvia === b.lluvia && a.agua === b.agua && a.temperatura === b.temperatura && a.humedad === b.humedad

/** Barra 0–100 % con las tres zonas de riesgo y las marcas del riesgo real y del escenario (una sola si coinciden). */
function Termometro({ real, escenario, mismo }: { real: number; escenario: number; mismo: boolean }) {
  const zonas = [{ desde: 0, hasta: 0.15, color: COLOR_NIVEL.bajo }, { desde: 0.15, hasta: 0.5, color: COLOR_NIVEL.medio }, { desde: 0.5, hasta: 1, color: COLOR_NIVEL.alto }]
  return (
    <div className="pt-7 pb-6">
      <div className="relative">
        <div className="flex h-2 gap-[3px]">
          {zonas.map(z => <span key={z.desde} className="h-full rounded-full" style={{ width: `${(z.hasta - z.desde) * 100}%`, background: z.color }} />)}
        </div>
        {!mismo && (
          <>
            <span className="absolute top-1/2 size-3.5 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white bg-black" style={{ left: `${real * 100}%` }} />
            <span className="absolute -top-6 -translate-x-1/2 whitespace-nowrap text-[0.74rem] text-tinta-3" style={{ left: `${real * 100}%` }}>Real</span>
          </>
        )}
        <motion.span className="absolute top-1/2 size-3.5 -translate-x-1/2 -translate-y-1/2 rounded-full bg-white shadow-[0_0_12px_rgb(255_255_255/0.7)]"
          animate={{ left: `${escenario * 100}%` }} transition={{ type: 'spring', duration: 0.6, bounce: 0.15 }} />
        {!mismo && (
          <motion.span className="absolute top-4 -translate-x-1/2 whitespace-nowrap text-[0.74rem] text-tinta"
            animate={{ left: `${escenario * 100}%` }} transition={{ type: 'spring', duration: 0.6, bounce: 0.15 }}>Escenario</motion.span>
        )}
      </div>
      <div className="mt-8 flex text-[0.76rem] text-tinta-3">
        <span style={{ width: '15%' }}>Bajo</span><span style={{ width: '35%' }}>Medio <span className="cifra">· 15 %</span></span><span>Alto <span className="cifra">· 50 %</span></span>
      </div>
    </div>
  )
}

interface Resultado { probabilidad: number; nivel: Nivel }
interface Preset<E> { valor: string; texto: string; esc: E; detalle: string }
interface Control { etiqueta: string; valor: number; min: number; max: number; paso: number; formato: (v: number) => string; alCambiar: (v: number) => void }

/**
 * Cuerpo común de los dos simuladores: escenarios listos, el riesgo resultante y los controles. «A mano» no es un
 * escenario: al tocarla marca los controles para que se muevan, y queda elegida sola cuando alguno cambia.
 */
function Panel<E>({ presets, preset, alElegir, real, simulado, calculando, error, nombre, controles, pregunta, respuesta }: {
  presets: Preset<E>[]; preset: Preset<E> | undefined; alElegir: (e: E) => void
  real?: Resultado; simulado?: Resultado; calculando?: boolean; error?: Error
  nombre: string; controles: Control[]; pregunta: string; respuesta: string
}) {
  const [guiar, setGuiar] = useState(false)
  const esReal = preset?.valor === 'real'
  const cambio = real && simulado ? (simulado.probabilidad - real.probabilidad) * 100 : 0

  return (
    <div className="flex flex-1 flex-col gap-6">
      <div className="-mx-1 overflow-x-auto px-1 pb-1">
        <Segmentado etiqueta="Escenario" valor={preset?.valor ?? 'propio'}
          opciones={[...presets.map(p => ({ valor: p.valor, texto: p.texto })), { valor: 'propio', texto: 'A mano', aparte: true, titulo: 'Mueve los controles de abajo' }]}
          alCambiar={v => {
            const p = presets.find(x => x.valor === v)
            setGuiar(!p)
            if (p) alElegir(p.esc)
          }} />
      </div>
      {error ? <p className="text-[0.8rem] text-tinta-2">{error.message}</p> : !real || !simulado ? <Esqueleto className="h-40" /> : (
        <div>
          <div className="flex flex-wrap items-end gap-x-8 gap-y-3">
            {!esReal && (
              <div>
                <p className="text-[0.76rem] text-tinta-3">Riesgo real</p>
                <p className="cifra mt-1 text-[2.2rem] font-medium leading-none tracking-[-0.04em] text-tinta-3">{porcentaje(real.probabilidad)}</p>
              </div>
            )}
            <div>
              <p className="text-[0.76rem] text-tinta-3">{esReal ? `Riesgo de ${nombre}` : `Con ${preset ? preset.texto.toLowerCase() : 'este escenario'}`}</p>
              <p className={`cifra mt-1 text-[2.2rem] font-medium leading-none tracking-[-0.04em] transition-opacity ${calculando ? 'opacity-40' : ''}`}
                style={{ color: COLOR_NIVEL[simulado.nivel] }}>{porcentaje(simulado.probabilidad)}</p>
            </div>
            {!esReal && (
              <p className={`cifra pb-1 text-[0.9rem] font-medium ${cambio > 0.05 ? 'text-rojo' : cambio < -0.05 ? 'text-verde' : 'text-tinta-2'}`}>
                {Math.abs(cambio) < 0.05 ? 'Sin cambio' : `${cambio > 0 ? '+' : '−'}${numero(Math.abs(cambio), 1)} puntos`}
              </p>
            )}
          </div>
          <Termometro real={real.probabilidad} escenario={simulado.probabilidad} mismo={esReal} />
          <p className="text-[0.8rem] text-tinta-2" aria-live="polite">
            {guiar && preset ? 'Mueve cualquiera de los controles marcados para armar tu escenario.' : preset ? `${preset.detalle}.` : 'Escenario armado a mano con los controles de abajo.'}
          </p>
          <Detalle resumen={pregunta}>{respuesta}</Detalle>
        </div>
      )}
      <div className={`mt-auto grid gap-x-8 gap-y-5 border-t border-white/[0.06] pt-5 sm:grid-cols-2 ${controles.length === 3 ? 'xl:grid-cols-3' : 'xl:grid-cols-4'} ${guiar ? 'guiando' : ''}`}>
        {controles.map(c => <Deslizador key={c.etiqueta} {...c} alCambiar={v => { setGuiar(false); c.alCambiar(v) }} />)}
      </div>
    </div>
  )
}

/** Dengue: cambia el clima y la API recalcula el riesgo. */
function SimuladorClima({ cod, nombre, aguaObservada }: { cod: string; nombre: string; aguaObservada: number | null }) {
  const [esc, setEsc] = useState<Escenario>(PRESETS[0].esc)
  const [resultado, setResultado] = useState<{ clave: string; sim?: Simulacion; error?: Error } | null>(null)
  const clave = `${cod}|${esc.lluvia}|${esc.agua}|${esc.temperatura}|${esc.humedad}`

  useEffect(() => {
    let vigente = true
    const reloj = setTimeout(() => {
      const q = new URLSearchParams({ enfermedad: 'dengue', provincia: cod, factor_lluvia: String(esc.lluvia), delta_temperatura: String(esc.temperatura), delta_humedad: String(esc.humedad) })
      if (esc.agua != null) q.set('agua_pct', String(esc.agua))
      pedirJson<Simulacion>(`/api/simulador?${q}`).then(
        sim => { if (vigente) setResultado({ clave, sim }) },
        error => { if (vigente) setResultado({ clave, error }) })
    }, 250)
    return () => { vigente = false; clearTimeout(reloj) }
  }, [clave, cod, esc])

  const signo = (v: number, unidad: string, decimales = 0) => v === 0 ? 'Real' : `${v > 0 ? '+' : '−'}${numero(Math.abs(v), decimales)} ${unidad}`
  return (
    <Panel presets={PRESETS} preset={PRESETS.find(p => igual(p.esc, esc))} alElegir={setEsc} nombre={nombre}
      real={resultado?.sim?.observado} simulado={resultado?.sim?.simulado} calculando={resultado?.clave !== clave} error={resultado?.error}
      pregunta="¿Por qué el clima mueve pocos puntos?"
      respuesta="El pronóstico se apoya sobre todo en los casos y brotes recientes; el clima solo empuja un poco hacia arriba o hacia abajo."
      controles={[
        { etiqueta: 'Lluvia (últimas 5 semanas)', valor: esc.lluvia, min: 0, max: 5, paso: 0.1, formato: v => v === 1 ? 'Real' : `× ${numero(v, 1)}`, alCambiar: v => setEsc(e => ({ ...e, lluvia: v })) },
        { etiqueta: 'Agua estancada', valor: esc.agua ?? aguaObservada ?? 0, min: 0, max: 30, paso: 0.5, formato: v => esc.agua == null ? `${numero(v, 1)} % · Real` : `${numero(v, 1)} %`, alCambiar: v => setEsc(e => ({ ...e, agua: v })) },
        { etiqueta: 'Temperatura', valor: esc.temperatura, min: -5, max: 5, paso: 0.5, formato: v => signo(v, '°C', 1), alCambiar: v => setEsc(e => ({ ...e, temperatura: v })) },
        { etiqueta: 'Humedad', valor: esc.humedad, min: -25, max: 25, paso: 1, formato: v => signo(v, 'puntos'), alCambiar: v => setEsc(e => ({ ...e, humedad: v })) },
      ]} />
  )
}

/** Leptospirosis: su modelo no usa el clima, así que lo que cambia son los casos y el tiempo desde el último brote. */
function SimuladorCasos({ cod, nombre }: { cod: string; nombre: string }) {
  const explicacion = useConsulta<Explicacion>(`/api/explicacion?enfermedad=leptospirosis&provincia=${cod}`)
  const e = explicacion.datos
  const reales = e ? casosReales(e) : { casos: 0, casosAntes: 0, semanasSinBrote: 52 }
  const [cambios, setCambios] = useState<Partial<EscenarioCasos>>({})
  const esc = { ...reales, ...cambios }
  const presets: Preset<Partial<EscenarioCasos>>[] = [
    { valor: 'real', texto: 'Casos reales', esc: {}, detalle: 'Los casos que notificó el MSP' },
    { valor: 'mas', texto: 'Más casos', esc: { casos: 20, casosAntes: 20 }, detalle: '20 casos esta semana y 20 la semana pasada' },
    { valor: 'sin', texto: 'Sin casos', esc: { casos: 0, casosAntes: 0 }, detalle: 'Dos semanas seguidas sin ningún caso' },
    { valor: 'brote', texto: 'Brote reciente', esc: { semanasSinBrote: 1 }, detalle: 'Un brote la semana pasada, con los mismos casos' },
    { valor: 'calma', texto: 'Un año sin brotes', esc: { semanasSinBrote: 52 }, detalle: 'Un año o más sin ningún brote, con los mismos casos' },
  ]
  const mismo = (a: EscenarioCasos, b: EscenarioCasos) => a.casos === b.casos && a.casosAntes === b.casosAntes && a.semanasSinBrote === b.semanasSinBrote
  // Dos escenarios pueden dar los mismos valores (una provincia que ya tiene 0 casos): manda el que se tocó
  const [tocado, setTocado] = useState('real')
  const coinciden = presets.filter(p => mismo({ ...reales, ...p.esc }, esc))
  const preset = coinciden.find(p => p.valor === tocado) ?? coinciden[0]
  const mover = (campo: keyof EscenarioCasos) => (v: number) => setCambios(c => ({ ...c, [campo]: v }))
  const casos = (real: number) => (v: number) => v === real ? `${numero(v)} · Real` : numero(v)

  return (
    <Panel presets={presets} preset={preset} nombre={nombre}
      alElegir={x => { setCambios(x); setTocado(presets.find(p => p.esc === x)?.valor ?? 'real') }}
      real={e} simulado={e && simularCasos(e, esc)} error={explicacion.error}
      pregunta="¿Por qué aquí no se mueve el clima?"
      respuesta="El modelo de leptospirosis se guía solo por los casos recientes y por el tiempo desde el último brote; la lluvia y la temperatura no cambian su pronóstico."
      controles={[
        { etiqueta: 'Casos de la semana', valor: esc.casos, min: 0, max: Math.max(40, reales.casos), paso: 1, formato: casos(reales.casos), alCambiar: mover('casos') },
        { etiqueta: 'Casos de la semana pasada', valor: esc.casosAntes, min: 0, max: Math.max(40, reales.casosAntes), paso: 1, formato: casos(reales.casosAntes), alCambiar: mover('casosAntes') },
        { etiqueta: 'Semanas desde el último brote', valor: esc.semanasSinBrote, min: 1, max: 52, paso: 1, formato: v => `${v === 52 ? '52 o más' : v}${v === reales.semanasSinBrote ? ' · Real' : ''}`, alCambiar: mover('semanasSinBrote') },
      ]} />
  )
}

const PASOS = ['Leyendo los aportes del modelo', 'Revisando los casos y brotes', 'Comparando con las provincias vecinas', 'Redactando el resumen', 'Revisando las cifras']

/** El resumen en palabras (lo redacta Ollama en 5 a 20 s; si no responde, la API devuelve la plantilla). */
function Redaccion({ cod, className }: { cod: string; className: string }) {
  const { enfermedad, riesgo, elegirProvincia } = useTablero()
  const texto = useConsulta<TextoExplicacion>(`/api/explicacion/texto?enfermedad=${enfermedad}&provincia=${cod}`)
  const [paso, setPaso] = useState(0)
  useEffect(() => {
    if (!texto.cargando) return
    const reloj = setInterval(() => setPaso(p => Math.min(p + 1, PASOS.length - 1)), 3500)
    return () => { clearInterval(reloj); setPaso(0) }
  }, [texto.cargando])
  const provincias = useMemo(() => (riesgo.datos ?? []).map(r => ({ nombre: r.provincia, cod: r.cod_provincia })), [riesgo.datos])

  return (
    <Tarjeta className={className} titulo="En resumen"
      subtitulo="Por qué la provincia tiene ese riesgo y qué conviene hacer.">
      {texto.error ? <ErrorCarga error={texto.error} reintentar={texto.reintentar} /> : texto.datos ? (
        <div className="text-[0.95rem] leading-relaxed text-tinta/90">
          <TextoRico texto={texto.datos.texto} provincias={provincias} alElegir={c => elegirProvincia(c)} />
        </div>
      ) : (
        <div className="flex flex-col gap-3" role="status">
          <AnimatePresence mode="wait">
            <motion.p key={paso} initial={{ opacity: 0, y: 4 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -4 }} className="text-[0.82rem] text-tinta-2">
              {PASOS[paso]}…
            </motion.p>
          </AnimatePresence>
          <Esqueleto className="h-4 w-full" /><Esqueleto className="h-4 w-[92%]" /><Esqueleto className="h-4 w-[70%]" />
        </div>
      )}
    </Tarjeta>
  )
}

export default function Escenarios() {
  const { riesgo, provincia, enfermedad } = useTablero()
  const r = riesgo.datos?.find(x => x.cod_provincia === provincia)
  const nombre = r?.provincia ?? 'la provincia'

  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <div className="col-span-12"><SelectorProvincia /></div>
      {provincia && (
        <Tarjeta className="col-span-12" titulo={enfermedad === 'dengue' ? '¿Y si cambia el clima?' : '¿Y si cambian los casos?'}
          subtitulo="Elige un escenario o mueve cada variable.">
          {enfermedad === 'dengue'
            ? <SimuladorClima key={provincia} cod={provincia} nombre={nombre} aguaObservada={r?.agua_estancada_pct ?? null} />
            : <SimuladorCasos key={provincia} cod={provincia} nombre={nombre} />}
        </Tarjeta>
      )}
      {provincia && <Redaccion cod={provincia} className="col-span-12" />}
    </div>
  )
}
