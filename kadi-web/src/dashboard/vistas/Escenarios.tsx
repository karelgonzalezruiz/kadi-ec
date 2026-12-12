import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { SelectorProvincia } from '../componentes/SelectorProvincia'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { TextoRico } from '../componentes/texto'
import { pedirJson, useConsulta } from '../datos/consulta'
import type { Aporte, Explicacion, Simulacion, TextoExplicacion } from '../datos/tipos'
import { useTablero } from '../estado'
import { Leyenda } from '../graficos/base'
import { COLOR, COLOR_NIVEL, NOMBRE_NIVEL } from '../graficos/util'

const VISIBLES = 9

function valorAporte(a: Aporte) {
  const v = Math.abs(a.valor) >= 100 ? numero(a.valor) : numero(a.valor, Math.abs(a.valor) >= 10 ? 1 : 2)
  const p = Math.abs(a.promedio) >= 100 ? numero(a.promedio) : numero(a.promedio, Math.abs(a.promedio) >= 10 ? 1 : 2)
  return { v, p }
}

/** Barras divergentes: a la derecha lo que sube el riesgo (rojo), a la izquierda lo que lo baja (verde). */
function Aportes({ explicacion }: { explicacion: Explicacion }) {
  const [todas, setTodas] = useState(false)
  const [activa, setActiva] = useState<string | null>(null)
  const ordenadas = [...explicacion.aportes].sort((a, b) => Math.abs(b.aporte) - Math.abs(a.aporte))
  const filas = todas ? ordenadas : ordenadas.slice(0, VISIBLES)
  const max = Math.max(0.01, ...ordenadas.map(a => Math.abs(a.aporte)))
  return (
    <div className="flex flex-col">
      <div className="mono mb-2 grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] text-[0.64rem] uppercase tracking-[0.06em] text-tinta-3">
        <span />
        <span className="flex justify-between"><span>← baja el riesgo</span><span>sube el riesgo →</span></span>
      </div>
      <ul className="flex flex-col">
        {filas.map((a, i) => {
          const { v, p } = valorAporte(a)
          const sube = a.aporte > 0
          const ancho = (Math.abs(a.aporte) / max) * 40
          return (
            <li key={a.variable} onPointerEnter={() => setActiva(a.variable)} onPointerLeave={() => setActiva(null)}
              className={`grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] items-center gap-4 rounded-[0.6rem] px-2 py-2 transition-colors ${activa === a.variable ? 'bg-white/[0.04]' : ''}`}>
              <div className="min-w-0">
                <p className="truncate text-[0.8rem] text-tinta-2 first-letter:uppercase" title={a.descripcion}>{a.descripcion}</p>
                <p className="mono mt-0.5 text-[0.66rem] text-tinta-3">
                  {activa === a.variable ? <>esta semana <span className="text-tinta">{v}</span> · promedio {p}</> : a.variable}
                </p>
              </div>
              <div className="relative h-6">
                <span className="absolute inset-y-0 left-1/2 w-px bg-white/15" />
                <motion.span className="absolute top-1/2 h-3 -translate-y-1/2 rounded-[3px]"
                  style={{ background: sube ? COLOR.rojo : COLOR.verde, [sube ? 'left' : 'right']: '50%', originX: sube ? 0 : 1 }}
                  initial={{ width: 0 }} animate={{ width: `${Math.max(0.6, ancho)}%` }}
                  transition={{ duration: 0.7, delay: i * 0.04, ease: [0.22, 1, 0.36, 1] }} />
                <span className="mono absolute top-1/2 -translate-y-1/2 text-[0.66rem] text-tinta-2"
                  style={sube ? { left: `calc(50% + ${ancho}% + 6px)` } : { right: `calc(50% + ${ancho}% + 6px)` }}>
                  {sube ? '+' : '−'}{numero(Math.abs(a.aporte), 2)}
                </span>
              </div>
            </li>
          )
        })}
      </ul>
      {ordenadas.length > VISIBLES && (
        <button type="button" onClick={() => setTodas(t => !t)} className="mt-3 self-start text-[0.76rem] text-tinta-3 transition-colors hover:text-tinta">
          {todas ? 'Ver solo las principales' : `Ver las ${ordenadas.length} variables`}
        </button>
      )}
    </div>
  )
}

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

/** Simulador «¿y si llueve?»: deslizadores que piden a la API el riesgo con otro clima. */
function Simulador({ cod, aguaObservada }: { cod: string; aguaObservada: number | null }) {
  const { enfermedad } = useTablero()
  const inicial: Escenario = { lluvia: 1, agua: null, temperatura: 0, humedad: 0 }
  const [esc, setEsc] = useState<Escenario>(inicial)
  const [resultado, setResultado] = useState<{ clave: string; sim?: Simulacion; error?: Error } | null>(null)
  const clave = `${enfermedad}|${cod}|${esc.lluvia}|${esc.agua}|${esc.temperatura}|${esc.humedad}`

  useEffect(() => {
    let vigente = true
    const reloj = setTimeout(() => {
      const q = new URLSearchParams({ enfermedad, provincia: cod, factor_lluvia: String(esc.lluvia), delta_temperatura: String(esc.temperatura), delta_humedad: String(esc.humedad) })
      if (esc.agua != null) q.set('agua_pct', String(esc.agua))
      pedirJson<Simulacion>(`/api/simulador?${q}`).then(
        sim => { if (vigente) setResultado({ clave, sim }) },
        error => { if (vigente) setResultado({ clave, error }) })
    }, 280)
    return () => { vigente = false; clearTimeout(reloj) }
  }, [clave, enfermedad, cod, esc])

  const sim = resultado?.sim
  const calculando = resultado?.clave !== clave
  const cambio = sim?.cambio_puntos ?? 0
  const sinCambios = esc.lluvia === 1 && esc.agua == null && esc.temperatura === 0 && esc.humedad === 0

  return (
    <div className="flex flex-1 flex-col gap-5">
      <div className="grid grid-cols-2 gap-3">
        {sim ? (['observado', 'simulado'] as const).map(k => {
          const e = sim[k]
          return (
            <div key={k} className={`rounded-[1rem] border p-4 transition-colors ${k === 'simulado' ? 'border-white/15 bg-white/[0.05]' : 'border-white/[0.07]'}`}>
              <p className="text-[0.72rem] text-tinta-3">{k === 'observado' ? 'Con el clima real' : 'Con tu escenario'}</p>
              <p className={`cifra mt-1.5 text-[2rem] font-medium leading-none tracking-[-0.04em] transition-opacity ${calculando && k === 'simulado' ? 'opacity-40' : ''}`}>
                {porcentaje(e.probabilidad)}
              </p>
              <p className="mt-2 flex items-center gap-1.5 text-[0.72rem] text-tinta-2">
                <span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[e.nivel] }} />riesgo {NOMBRE_NIVEL[e.nivel].toLowerCase()}
              </p>
            </div>
          )
        }) : resultado?.error ? <p className="col-span-2 text-[0.8rem] text-tinta-2">{resultado.error.message}</p> : <><Esqueleto className="h-28" /><Esqueleto className="h-28" /></>}
      </div>
      {sim && (
        <p className="text-[0.8rem] text-tinta-2">
          {sinCambios ? 'Mueve los controles para probar otro clima.' : (
            <>Cambio: <span className={`mono rounded-full px-2 py-0.5 text-[0.72rem] ${cambio > 0 ? 'bg-rojo/12 text-rojo' : cambio < 0 ? 'bg-verde/12 text-verde' : 'bg-white/[0.06] text-tinta-2'}`}>
              {cambio > 0 ? '+' : cambio < 0 ? '−' : ''}{numero(Math.abs(cambio), 1)} pp</span>
              {Math.abs(cambio) < 1 && ' · el modelo se apoya sobre todo en los casos recientes, no en el clima.'}</>
          )}
        </p>
      )}
      <div className="flex flex-col gap-5">
        <Deslizador etiqueta="Lluvia (últimas 5 semanas)" valor={esc.lluvia} min={0} max={5} paso={0.1}
          formato={v => v === 1 ? 'la real' : `× ${numero(v, 1)}`} alCambiar={v => setEsc(e => ({ ...e, lluvia: v }))} />
        <Deslizador etiqueta="Agua estancada" valor={esc.agua ?? aguaObservada ?? 0} min={0} max={30} paso={0.5}
          formato={v => `${numero(v, 1)} %`} alCambiar={v => setEsc(e => ({ ...e, agua: v }))} />
        <Deslizador etiqueta="Temperatura" valor={esc.temperatura} min={-5} max={5} paso={0.5}
          formato={v => v === 0 ? 'la real' : `${v > 0 ? '+' : '−'}${numero(Math.abs(v), 1)} °C`} alCambiar={v => setEsc(e => ({ ...e, temperatura: v }))} />
        <Deslizador etiqueta="Humedad" valor={esc.humedad} min={-25} max={25} paso={1}
          formato={v => v === 0 ? 'la real' : `${v > 0 ? '+' : '−'}${Math.abs(v)} pp`} alCambiar={v => setEsc(e => ({ ...e, humedad: v }))} />
      </div>
      {!sinCambios && (
        <button type="button" onClick={() => setEsc(inicial)} className="self-start text-[0.76rem] text-tinta-3 transition-colors hover:text-tinta">
          Volver al clima real
        </button>
      )}
    </div>
  )
}

const PASOS = ['Leyendo los aportes del modelo', 'Revisando los casos y brotes', 'Comparando con las provincias vecinas', 'Redactando con Qwen', 'Verificando las cifras']

/** El párrafo que redacta Ollama (5 a 20 s); si no responde, la API devuelve la plantilla. */
function Redaccion({ cod }: { cod: string }) {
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
    <Tarjeta className="col-span-12" titulo="La explicación, en palabras"
      subtitulo="Las razones salen de los datos con frases fijas; Qwen redacta el resto y el sistema revisa que no cambie ninguna cifra."
      accion={texto.datos && (
        <span className={`mono rounded-full px-2.5 py-1 text-[0.68rem] ${texto.datos.fuente === 'ollama' ? 'bg-verde/12 text-verde' : 'bg-white/[0.06] text-tinta-2'}`}>
          {texto.datos.fuente === 'ollama' ? `Redactada por ${texto.datos.modelo ?? 'Qwen'}` : 'Plantilla del sistema'}
        </span>
      )}>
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
  const explicacion = useConsulta<Explicacion>(provincia ? `/api/explicacion?enfermedad=${enfermedad}&provincia=${provincia}` : null)
  const r = riesgo.datos?.find(x => x.cod_provincia === provincia)

  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <div className="col-span-12 flex flex-wrap items-center gap-4">
        <SelectorProvincia />
        {enfermedad === 'leptospirosis' && (
          <p className="text-[0.78rem] text-tinta-3">En leptospirosis el modelo no usa el clima: el simulador no moverá el riesgo.</p>
        )}
      </div>
      <Tarjeta className="col-span-12 xl:col-span-7" titulo="Por qué ese riesgo"
        subtitulo="Cuánto suma o resta cada variable al riesgo según la regresión logística (en log-odds). Pasa el mouse para ver su valor."
        accion={<Leyenda items={[{ color: COLOR.rojo, nombre: 'Sube', trazo: 'barra' }, { color: COLOR.verde, nombre: 'Baja', trazo: 'barra' }]} />}>
        {explicacion.error ? <ErrorCarga error={explicacion.error} reintentar={explicacion.reintentar} />
          : explicacion.datos ? <Aportes explicacion={explicacion.datos} /> : <Esqueleto className="h-96" />}
      </Tarjeta>
      <Tarjeta className="col-span-12 xl:col-span-5" titulo="¿Y si llueve?" subtitulo={`Cambia el clima de ${r?.provincia ?? 'la provincia'} y mira cómo responde el riesgo.`}>
        {provincia && <Simulador key={`${enfermedad}${provincia}`} cod={provincia} aguaObservada={r?.agua_estancada_pct ?? null} />}
      </Tarjeta>
      {provincia && <Redaccion cod={provincia} />}
    </div>
  )
}
