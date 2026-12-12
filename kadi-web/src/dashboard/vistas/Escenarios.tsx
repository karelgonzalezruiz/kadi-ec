import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { SelectorProvincia } from '../componentes/SelectorProvincia'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { TextoRico } from '../componentes/texto'
import { consultar, pedirJson, useConsulta } from '../datos/consulta'
import type { Explicacion, Simulacion, TextoExplicacion } from '../datos/tipos'
import { useTablero } from '../estado'
import { COLOR, COLOR_NIVEL, NOMBRE_NIVEL } from '../graficos/util'

interface Control {
  clave: string
  nombre: string
  fuente: string
  variable: string
  /** Los dos extremos del deslizador, como parámetros del simulador */
  extremos: [Record<string, string>, Record<string, string>]
  textos: [string, string]
  formato: (v: number) => string
}

const CONTROLES: Control[] = [
  { clave: 'agua', nombre: 'Agua estancada', fuente: 'Sentinel-1', variable: 'agua_estancada_pct', extremos: [{ agua_pct: '0' }, { agua_pct: '30' }],
    textos: ['sin agua estancada', 'con 30 % bajo agua'], formato: v => `${numero(v, 2)} %` },
  { clave: 'lluvia', nombre: 'Lluvia', fuente: 'CHIRPS', variable: 'lluvia_mm', extremos: [{ factor_lluvia: '0' }, { factor_lluvia: '5' }],
    textos: ['sin lluvia', 'con 5 veces la lluvia'], formato: v => `${numero(v, 1)} mm` },
  { clave: 'temperatura', nombre: 'Temperatura', fuente: 'Open-Meteo', variable: 'temp_media_c', extremos: [{ delta_temperatura: '-5' }, { delta_temperatura: '5' }],
    textos: ['5 °C menos', '5 °C más'], formato: v => `${numero(v, 1)} °C` },
  { clave: 'humedad', nombre: 'Humedad', fuente: 'Open-Meteo', variable: 'humedad_media_pct', extremos: [{ delta_humedad: '-25' }, { delta_humedad: '25' }],
    textos: ['25 puntos menos', '25 puntos más'], formato: v => `${numero(v, 0)} %` },
]

const familia = (v: string) => /^(lluvia|agua|temp|humedad)/.test(v) ? 'clima' : /^(vecinos|densidad|sin_|cos_)/.test(v) ? 'otros' : 'casos'

interface Efecto { clave: string; bajo: number; alto: number }

/** Lo que cambia el riesgo si cada variable del simulador va de su mínimo a su máximo (pide los 8 escenarios a la API). */
function useEfectos(enfermedad: string, cod: string) {
  const [estado, setEstado] = useState<{ clave: string; base?: number; efectos?: Efecto[]; error?: Error } | null>(null)
  const clave = `${enfermedad}|${cod}`
  useEffect(() => {
    let vigente = true
    const pedir = (q: Record<string, string>) => consultar<Simulacion>(`/api/simulador?${new URLSearchParams({ enfermedad, provincia: cod, ...q })}`)
    Promise.all(CONTROLES.map(c => Promise.all(c.extremos.map(pedir)))).then(
      res => {
        if (!vigente) return
        const base = res[0][0].observado.probabilidad
        setEstado({ clave, base, efectos: res.map(([b, a], i) => ({ clave: CONTROLES[i].clave, bajo: b.simulado.probabilidad - base, alto: a.simulado.probabilidad - base })) })
      },
      error => { if (vigente) setEstado({ clave, error }) })
    return () => { vigente = false }
  }, [clave, enfermedad, cod])
  return estado?.clave === clave ? estado : null
}

const pp = (v: number) => `${v > 0.00049 ? '+' : v < -0.00049 ? '−' : ''}${numero(Math.abs(v) * 100, 1)} pp`

/** Las variables que se pueden mover en el simulador: cuánto cambia el riesgo entre sus dos extremos. */
function Variables({ explicacion, cod }: { explicacion: Explicacion; cod: string }) {
  const { enfermedad } = useTablero()
  const efectos = useEfectos(enfermedad, cod)
  const porVariable = new Map(explicacion.aportes.map(a => [a.variable, a]))
  const total = explicacion.aportes.reduce((s, a) => s + Math.abs(a.aporte), 0) || 1
  const parte = (f: string) => explicacion.aportes.filter(a => familia(a.variable) === f).reduce((s, a) => s + Math.abs(a.aporte), 0) / total
  const partes = [{ f: 'casos', nombre: 'Casos y brotes recientes', color: '#fff' }, { f: 'clima', nombre: 'Clima y agua', color: COLOR.azul }, { f: 'otros', nombre: 'Vecinas, población y época', color: COLOR.grisApagado }]
    .map(p => ({ ...p, valor: parte(p.f) }))
  const max = Math.max(0.02, ...(efectos?.efectos ?? []).flatMap(e => [Math.abs(e.bajo), Math.abs(e.alto)]))
  const quieto = efectos?.efectos?.every(e => Math.abs(e.bajo) < 0.0005 && Math.abs(e.alto) < 0.0005)

  return (
    <div className="flex flex-1 flex-col justify-between gap-6">
      {efectos?.error ? <p className="text-[0.8rem] text-tinta-2">{efectos.error.message}</p> : !efectos?.efectos ? <Esqueleto className="h-72" /> : quieto ? (
        <p className="rounded-[0.9rem] border border-white/[0.06] bg-white/[0.02] px-4 py-4 text-[0.86rem] leading-relaxed text-tinta-2">
          El modelo de leptospirosis se guía por los casos y brotes recientes. La lluvia, el agua estancada, la temperatura y la humedad no cambian su pronóstico,
          así que aquí ninguna de las cuatro mueve el riesgo.
        </p>
      ) : (
        <ul className="flex flex-col">
          {CONTROLES.map((c, i) => {
            const e = efectos.efectos!.find(x => x.clave === c.clave)!
            const a = porVariable.get(c.variable)
            return (
              <li key={c.clave} className="grid grid-cols-[minmax(0,0.8fr)_minmax(0,1.4fr)] items-center gap-5 border-b border-white/[0.05] py-4 last:border-0">
                <div className="min-w-0">
                  <p className="text-[0.86rem] text-tinta">{c.nombre} <span className="mono ml-1 text-[0.62rem] text-tinta-3">{c.fuente}</span></p>
                  {a && <p className="mt-1 text-[0.72rem] text-tinta-3">esta semana <span className="cifra text-tinta-2">{c.formato(a.valor)}</span> · promedio del país {c.formato(a.promedio)}</p>}
                </div>
                <div>
                  {[{ v: e.bajo, t: c.textos[0] }, { v: e.alto, t: c.textos[1] }].map(({ v, t }, k) => {
                    const ancho = (Math.abs(v) / max) * 36
                    return (
                      <div key={k} className="grid grid-cols-[8.5rem_minmax(0,1fr)] items-center gap-3 py-1">
                        <span className="truncate text-right text-[0.7rem] text-tinta-3">{t}</span>
                        <div className="relative h-4">
                          <span className="absolute inset-y-0 left-1/2 w-px bg-white/15" />
                          <motion.span className="absolute top-1/2 h-2.5 -translate-y-1/2 rounded-[3px]"
                            style={{ background: v > 0 ? COLOR.rojo : COLOR.verde, [v > 0 ? 'left' : 'right']: '50%' }}
                            initial={{ width: 0 }} animate={{ width: `${Math.max(0.4, ancho)}%` }}
                            transition={{ duration: 0.7, delay: i * 0.06 + k * 0.03, ease: [0.22, 1, 0.36, 1] }} />
                          <span className="cifra absolute top-1/2 -translate-y-1/2 whitespace-nowrap text-[0.7rem] text-tinta-2"
                            style={v > 0 ? { left: `calc(50% + ${ancho}% + 6px)` } : { right: `calc(50% + ${ancho}% + 6px)` }}>{pp(v)}</span>
                        </div>
                      </div>
                    )
                  })}
                </div>
              </li>
            )
          })}
        </ul>
      )}
      <div>
        <p className="text-[0.74rem] text-tinta-3">De dónde sale el pronóstico de esta semana</p>
        <div className="mt-2 flex h-2.5 overflow-hidden rounded-full bg-white/[0.06]">
          {partes.map((p, i) => (
            <motion.span key={p.f} style={{ background: p.color }} initial={{ width: 0 }} animate={{ width: `${p.valor * 100}%` }}
              transition={{ duration: 0.8, delay: 0.2 + i * 0.1, ease: [0.22, 1, 0.36, 1] }} className="h-full" />
          ))}
        </div>
        <div className="mt-2.5 flex flex-wrap gap-x-5 gap-y-1 text-[0.72rem] text-tinta-3">
          {partes.map(p => (
            <span key={p.f} className="flex items-center gap-2"><span className="h-2 w-3 rounded-[2px]" style={{ background: p.color }} />{p.nombre} <span className="cifra text-tinta-2">{numero(p.valor * 100, 0)} %</span></span>
          ))}
        </div>
      </div>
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
    <div className="flex flex-1 flex-col justify-between gap-5">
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

const PASOS = ['Leyendo los aportes del modelo', 'Revisando los casos y brotes', 'Comparando con las provincias vecinas', 'Redactando el resumen', 'Revisando las cifras']

/** El resumen en palabras (lo redacta Ollama en 5 a 20 s; si no responde, la API devuelve la plantilla). */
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
    <Tarjeta className="col-span-12" titulo="En resumen"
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
      <Tarjeta className="col-span-12 xl:col-span-7" titulo="Lo que se puede mover"
        subtitulo={`Cuánto cambia el riesgo de ${r?.provincia ?? 'la provincia'} si cada variable del simulador llega a un extremo, con las demás como están.`}
        accion={<span className="flex gap-3 text-[0.72rem] text-tinta-3"><span className="flex items-center gap-1.5"><span className="h-2 w-3 rounded-[2px] bg-rojo" />sube (rojo)</span><span className="flex items-center gap-1.5"><span className="h-2 w-3 rounded-[2px] bg-verde" />baja (verde)</span></span>}>
        {explicacion.error ? <ErrorCarga error={explicacion.error} reintentar={explicacion.reintentar} />
          : explicacion.datos && provincia ? <Variables explicacion={explicacion.datos} cod={provincia} /> : <Esqueleto className="h-96" />}
      </Tarjeta>
      <Tarjeta className="col-span-12 xl:col-span-5" titulo="¿Y si llueve?" subtitulo={`Cambia el clima de ${r?.provincia ?? 'la provincia'} y mira cómo responde el riesgo.`}>
        {provincia && <Simulador key={`${enfermedad}${provincia}`} cod={provincia} aguaObservada={r?.agua_estancada_pct ?? null} />}
      </Tarjeta>
      {provincia && <Redaccion cod={provincia} />}
    </div>
  )
}
