import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { Segmentado } from '../componentes/Segmentado'
import { SelectorProvincia } from '../componentes/SelectorProvincia'
import { Detalle, ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { TextoRico } from '../componentes/texto'
import { pedirJson, useConsulta } from '../datos/consulta'
import type { Simulacion, TextoExplicacion } from '../datos/tipos'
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

const PRESETS: { valor: string; texto: string; esc: Escenario; detalle: string }[] = [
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

/** Simulador: escenarios listos o variables a mano; la API recalcula el riesgo con ese clima. */
function Simulador({ cod, nombre, aguaObservada }: { cod: string; nombre: string; aguaObservada: number | null }) {
  const { enfermedad } = useTablero()
  const [esc, setEsc] = useState<Escenario>(PRESETS[0].esc)
  const [resultado, setResultado] = useState<{ clave: string; sim?: Simulacion; error?: Error } | null>(null)
  const clave = `${enfermedad}|${cod}|${esc.lluvia}|${esc.agua}|${esc.temperatura}|${esc.humedad}`
  const preset = PRESETS.find(p => igual(p.esc, esc))

  useEffect(() => {
    let vigente = true
    const reloj = setTimeout(() => {
      const q = new URLSearchParams({ enfermedad, provincia: cod, factor_lluvia: String(esc.lluvia), delta_temperatura: String(esc.temperatura), delta_humedad: String(esc.humedad) })
      if (esc.agua != null) q.set('agua_pct', String(esc.agua))
      pedirJson<Simulacion>(`/api/simulador?${q}`).then(
        sim => { if (vigente) setResultado({ clave, sim }) },
        error => { if (vigente) setResultado({ clave, error }) })
    }, 250)
    return () => { vigente = false; clearTimeout(reloj) }
  }, [clave, enfermedad, cod, esc])

  const sim = resultado?.sim
  const calculando = resultado?.clave !== clave
  const cambio = sim?.cambio_puntos ?? 0
  const esReal = preset?.valor === 'real'
  const opciones = [...PRESETS.map(p => ({ valor: p.valor, texto: p.texto })), ...(preset ? [] : [{ valor: 'propio', texto: 'A mano' }])]

  return (
    <div className="flex flex-1 flex-col gap-6">
      <Segmentado etiqueta="Escenario" valor={preset?.valor ?? 'propio'} opciones={opciones}
        alCambiar={v => { const p = PRESETS.find(x => x.valor === v); if (p) setEsc(p.esc) }} />
      {resultado?.error ? <p className="text-[0.8rem] text-tinta-2">{resultado.error.message}</p> : !sim ? <Esqueleto className="h-40" /> : (
        <div>
          <div className="flex flex-wrap items-end gap-x-8 gap-y-3">
            {!esReal && (
              <div>
                <p className="text-[0.76rem] text-tinta-3">Riesgo real</p>
                <p className="cifra mt-1 text-[2.2rem] font-medium leading-none tracking-[-0.04em] text-tinta-3">{porcentaje(sim.observado.probabilidad)}</p>
              </div>
            )}
            <div>
              <p className="text-[0.76rem] text-tinta-3">{esReal ? `Riesgo de ${nombre}` : `Con ${preset ? preset.texto.toLowerCase() : 'este escenario'}`}</p>
              <p className={`cifra mt-1 text-[2.2rem] font-medium leading-none tracking-[-0.04em] transition-opacity ${calculando ? 'opacity-40' : ''}`}
                style={{ color: COLOR_NIVEL[sim.simulado.nivel] }}>{porcentaje(sim.simulado.probabilidad)}</p>
            </div>
            {!esReal && (
              <p className={`cifra pb-1 text-[0.9rem] font-medium ${cambio > 0.05 ? 'text-rojo' : cambio < -0.05 ? 'text-verde' : 'text-tinta-2'}`}>
                {Math.abs(cambio) < 0.05 ? 'Sin cambio' : `${cambio > 0 ? '+' : '−'}${numero(Math.abs(cambio), 1)} puntos`}
              </p>
            )}
          </div>
          <Termometro real={sim.observado.probabilidad} escenario={sim.simulado.probabilidad} mismo={esReal} />
          <p className="text-[0.8rem] text-tinta-2">{preset ? `${preset.detalle}.` : 'Escenario armado a mano con los controles de abajo.'}</p>
          <Detalle resumen="¿Por qué el clima mueve pocos puntos?">
            El pronóstico se apoya sobre todo en los casos y brotes recientes; el clima solo empuja un poco hacia arriba o hacia abajo.
          </Detalle>
        </div>
      )}
      <div className="mt-auto grid gap-x-8 gap-y-5 border-t border-white/[0.06] pt-5 sm:grid-cols-2 xl:grid-cols-4">
        <Deslizador etiqueta="Lluvia (últimas 5 semanas)" valor={esc.lluvia} min={0} max={5} paso={0.1}
          formato={v => v === 1 ? 'Real' : `× ${numero(v, 1)}`} alCambiar={v => setEsc(e => ({ ...e, lluvia: v }))} />
        <Deslizador etiqueta="Agua estancada" valor={esc.agua ?? aguaObservada ?? 0} min={0} max={30} paso={0.5}
          formato={v => esc.agua == null ? `${numero(v, 1)} % · Real` : `${numero(v, 1)} %`} alCambiar={v => setEsc(e => ({ ...e, agua: v }))} />
        <Deslizador etiqueta="Temperatura" valor={esc.temperatura} min={-5} max={5} paso={0.5}
          formato={v => v === 0 ? 'Real' : `${v > 0 ? '+' : '−'}${numero(Math.abs(v), 1)} °C`} alCambiar={v => setEsc(e => ({ ...e, temperatura: v }))} />
        <Deslizador etiqueta="Humedad" valor={esc.humedad} min={-25} max={25} paso={1}
          formato={v => v === 0 ? 'Real' : `${v > 0 ? '+' : '−'}${Math.abs(v)} puntos`} alCambiar={v => setEsc(e => ({ ...e, humedad: v }))} />
      </div>
    </div>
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
        <div className="max-w-[60rem] text-[0.95rem] leading-relaxed text-tinta/90">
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
  const conClima = enfermedad === 'dengue'

  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <div className="col-span-12 flex flex-wrap items-center gap-4">
        <SelectorProvincia />
        {!conClima && (
          <p className="text-[0.8rem] text-tinta-3">El modelo de leptospirosis se guía por los casos y brotes recientes, no por el clima: por eso aquí no hay simulador.</p>
        )}
      </div>
      {conClima && provincia && (
        <Tarjeta className="col-span-12" titulo="¿Y si cambia el clima?"
          subtitulo="Elige un escenario o mueve cada variable.">
          <Simulador key={provincia} cod={provincia} nombre={r?.provincia ?? 'la provincia'} aguaObservada={r?.agua_estancada_pct ?? null} />
        </Tarjeta>
      )}
      {provincia && <Redaccion cod={provincia} className="col-span-12" />}
    </div>
  )
}
