import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { LOGOS } from '../../landing/logos'
import { Icono, ICONOS } from '../componentes/Icono'
import { ChipColor, ChipNivel, FiltroNivel } from '../componentes/Nivel'
import { Detalle, ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { Alerta, Enfermedad, ErrorIngesta, Estado, Nivel } from '../datos/tipos'
import { useTablero } from '../estado'
import { Cifra } from '../graficos/Cifra'
import { QrTelegram } from '../../componentes/QrTelegram'
import { COLOR, COLOR_NIVEL, haceCuanto } from '../graficos/util'

const fecha = new Intl.DateTimeFormat('es-EC', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
const cuando = (a: Alerta) => a.recibida ?? a.generado
const claveAlerta = (a: Alerta) => `${a.cod_prov}|${a.enfermedad}|${a.anio}|${a.semana_epi}|${a.horizonte_semanas}|${cuando(a)}`

/** Los factores llegan con el nombre de la variable del modelo; aquí, como se leen. */
const FACTORES: Record<string, string> = {
  semanas_desde_brote: 'Semanas desde el último brote',
  brote: 'Si hay brote en curso',
  brote_lag1: 'Si hubo brote la semana pasada',
  vecinos_tasa_lag1: 'Casos en provincias vecinas',
  razon_umbral: 'Casos frente a lo normal',
  razon_umbral_lag1: 'Casos de la semana pasada frente a lo normal',
  casos: 'Casos de la semana',
  log_casos: 'Casos de la semana',
  casos_lag1: 'Casos de la semana pasada',
  log_casos_lag1: 'Casos de la semana pasada',
  casos_acum_4s: 'Casos de las últimas 4 semanas',
  tasa_100k: 'Casos por 100 mil habitantes',
  tendencia_1s: 'Subida de casos en una semana',
  tendencia_4s: 'Subida de casos en 4 semanas',
  lluvia_mm: 'Lluvia de la semana',
  lluvia_anomalia: 'Lluvia frente a lo normal',
  agua_estancada_pct: 'Agua estancada',
  temp_media_c: 'Temperatura media',
  humedad_media_pct: 'Humedad media',
  densidad_hab_km2: 'Densidad de población',
  sin_semana: 'Época del año',
  cos_semana: 'Época del año',
}
const nombreFactor = (f: string) => {
  const t = FACTORES[f] ?? f.replaceAll('_', ' ')
  return t.charAt(0).toUpperCase() + t.slice(1)
}
/** Sin repetidos: dos variables pueden leerse igual (casos y su logaritmo). */
const factores = (a: Alerta) => [...new Set(a.factores.map(nombreFactor))]

/** Reloj que avanza cada 30 s para que «hace X min» se mantenga al día. */
function useAhora() {
  const [ahora, setAhora] = useState(() => Date.now())
  useEffect(() => {
    const reloj = setInterval(() => setAhora(Date.now()), 30_000)
    return () => clearInterval(reloj)
  }, [])
  return ahora
}

/** Punto verde que late mientras el dashboard recibe alertas. */
function EnVivo({ conectado }: { conectado: boolean }) {
  return (
    <span className="flex items-center gap-2 text-[0.78rem] text-tinta-2">
      <span className="relative flex size-2">
        {conectado && <span className="absolute inset-0 animate-ping rounded-full bg-verde opacity-60" />}
        <span className={`relative size-2 rounded-full ${conectado ? 'bg-verde' : 'bg-tinta-3'}`} />
      </span>
      {conectado ? 'En vivo' : 'Reconectando…'}
    </span>
  )
}

/** Las alertas que entran en vivo y las guardadas, sin repetir, de la enfermedad elegida. */
function juntar(enVivo: Alerta[], historial: Alerta[] | undefined, enfermedad: Enfermedad) {
  const vistas = new Set<string>()
  return [...enVivo, ...(historial ?? [])].filter(a => {
    const k = claveAlerta(a)
    if (a.enfermedad !== enfermedad || vistas.has(k)) return false
    vistas.add(k)
    return true
  })
}

/** La alerta bajo el cursor: la comparten las barras del pulso y las filas del historial. */
interface Foco { foco: string | null; setFoco: (clave: string | null) => void }

/** Barras de las últimas alertas en orden de llegada; la más nueva brilla y la que se apunta se marca en el historial. */
function Pulso({ historial, foco, setFoco }: { historial: Alerta[] | undefined } & Foco) {
  const { enVivo, enfermedad } = useTablero()
  const ahora = useAhora()
  const estado = useConsulta<Estado>('/api/estado')
  const ultimas = juntar(enVivo.alertas, historial, enfermedad).slice(0, 48).reverse()
  const enfocada = foco ? ultimas.findIndex(a => claveAlerta(a) === foco) : -1
  // La etiqueta se corre lo mismo que avanza la barra: nunca se sale por los lados
  const sitio = ((enfocada + 0.5) / ultimas.length) * 100
  return (
    <Tarjeta className="col-span-12" titulo="Pulso de alertas" subtitulo={`Las últimas ${ultimas.length || 48} en orden de llegada; la altura es la probabilidad.`}
      accion={<EnVivo conectado={enVivo.conectado} />}>
      <div className="grid items-end gap-6 sm:grid-cols-[auto_minmax(0,1fr)] sm:gap-10">
        <div>
          <Cifra valor={(estado.datos?.alertas_registradas ?? 0) + enVivo.alertas.length} formato={v => numero(Math.round(v))} className="text-[2.8rem] font-medium leading-none tracking-[-0.04em]" />
          <p className="mt-2 text-[0.8rem] text-tinta-2">Alertas guardadas</p>
          <p className="mt-0.5 text-[0.76rem] text-tinta-3">La última, {haceCuanto(enVivo.alertas[0]?.recibida ?? estado.datos?.ultima_alerta, ahora).toLowerCase()}</p>
        </div>
        <div className="relative flex h-40 items-end" onPointerLeave={() => setFoco(null)}>
          {ultimas.map((a, i) => {
            const clave = claveAlerta(a)
            const color = COLOR_NIVEL[a.nivel]
            const activa = foco === clave
            const brilla = activa || (!foco && i === ultimas.length - 1)
            return (
              // La columna entera responde al cursor, para que las barras bajas también se alcancen
              <motion.div key={clave} layout="position" className="flex h-full min-w-0 flex-1 cursor-pointer items-end px-[1.5px]"
                onPointerEnter={() => setFoco(clave)} aria-label={`${a.provincia}: ${porcentaje(a.probabilidad)}`}>
                <motion.span className="block w-full rounded-t-[3px] transition-[filter,box-shadow] duration-200"
                  style={{ background: color, originY: 1, height: `${Math.max(4, a.probabilidad * 100)}%`,
                    filter: activa ? 'brightness(1.12)' : undefined, boxShadow: activa ? `0 0 22px 2px ${color}` : brilla ? `0 0 16px ${color}` : undefined }}
                  initial={{ scaleY: 0 }} animate={{ scaleY: 1 }} transition={{ duration: 0.5, delay: i * 0.012 }} />
              </motion.div>
            )
          })}
          {enfocada >= 0 && (
            <span className="vidrio-denso pointer-events-none absolute z-10 whitespace-nowrap rounded-[0.6rem] px-2.5 py-1.5 text-[0.76rem]"
              style={{ left: `${sitio}%`, transform: `translateX(-${sitio}%)`, bottom: `calc(${Math.max(4, ultimas[enfocada].probabilidad * 100)}% + 8px)` }}>
              <span className="text-tinta">{ultimas[enfocada].provincia}</span>
              <span className="cifra ml-1.5" style={{ color: COLOR_NIVEL[ultimas[enfocada].nivel] }}>{porcentaje(ultimas[enfocada].probabilidad)}</span>
            </span>
          )}
        </div>
      </div>
    </Tarjeta>
  )
}

const POR_PAGINA = 12

function Historial({ historial, error, reintentar, foco, setFoco }: { historial: Alerta[] | undefined; error?: Error; reintentar: () => void } & Foco) {
  const { enVivo, elegirProvincia, enfermedad } = useTablero()
  const [nivel, setNivel] = useState<Nivel | null>(null)
  const [cuantas, setCuantas] = useState(POR_PAGINA)
  const nuevas = new Set(enVivo.alertas.map(claveAlerta))
  const llegadas = enVivo.alertas.filter(a => a.enfermedad === enfermedad).length
  const filtradas = juntar(enVivo.alertas, historial, enfermedad).filter(a => !nivel || a.nivel === nivel)
  // Los factores casi no cambian de una alerta a otra: se dicen una vez, no en cada fila
  const comunes = filtradas.length ? factores(filtradas[0]).filter(f => filtradas.every(a => factores(a).includes(f))) : []
  return (
    <Tarjeta className="col-span-12" titulo="Historial de alertas" subtitulo="De la más reciente a la más antigua."
      accion={<FiltroNivel valor={nivel} alCambiar={setNivel} className="justify-end" />}>
      {error ? <ErrorCarga error={error} reintentar={reintentar} /> : !historial ? <Esqueleto className="h-80" /> : (
        <>
          <AnimatePresence initial={false}>
            {llegadas > 0 && (
              <motion.p initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} aria-live="polite"
                className="overflow-hidden text-[0.8rem] text-azul">
                <span className="block pb-3">{llegadas === 1 ? 'Llegó 1 alerta nueva' : `Llegaron ${llegadas} alertas nuevas`} mientras mirabas.</span>
              </motion.p>
            )}
          </AnimatePresence>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[46rem] text-left text-[0.8rem]">
              <thead>
                <tr className="border-b border-white/[0.07] text-[0.76rem] text-tinta-3">
                  {['Recibida', 'Provincia', 'Semana', 'Anticipación', 'Probabilidad', 'Nivel'].map((t, i) => (
                    <th key={t} className={`py-2.5 pr-4 font-normal ${i >= 2 ? 'text-center' : ''}`}>{t}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {filtradas.slice(0, cuantas).map(a => (
                  <tr key={claveAlerta(a)} className="border-b border-white/[0.04] transition-colors duration-150 last:border-0"
                    style={foco === claveAlerta(a) ? { background: `${COLOR_NIVEL[a.nivel]}24` } : undefined}
                    onPointerEnter={() => setFoco(claveAlerta(a))} onPointerLeave={() => setFoco(null)}>
                    <td className="cifra py-2.5 pr-4 text-tinta-3">{fecha.format(new Date(cuando(a)))}</td>
                    <td className="py-2.5 pr-4"><button type="button" onClick={() => elegirProvincia(a.cod_prov, true)} className="text-tinta hover:underline">{a.provincia}</button>
                      {nuevas.has(claveAlerta(a)) && <span className="ml-2 text-[0.74rem] text-azul">Nueva</span>}</td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta-2">{a.semana_epi} · {a.anio}</td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta-2">{a.horizonte_semanas} semanas</td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta" title={`Lo que más pesa:\n${factores(a).join('\n')}`}>{porcentaje(a.probabilidad)}</td>
                    <td className="py-2.5 pr-4 text-center"><ChipNivel nivel={a.nivel} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="mt-3 flex items-center justify-between text-[0.76rem] text-tinta-3">
            <span>{Math.min(cuantas, filtradas.length)} de {filtradas.length}</span>
            <div className="flex gap-2">
              {cuantas > POR_PAGINA && (
                <button type="button" onClick={() => setCuantas(POR_PAGINA)} className="rounded-full border border-white/[0.1] px-3 py-1 text-tinta-2 transition-colors hover:text-tinta">Ver menos</button>
              )}
              {cuantas < filtradas.length && (
                <button type="button" onClick={() => setCuantas(c => c + POR_PAGINA)} className="rounded-full border border-white/[0.1] px-3 py-1 text-tinta-2 transition-colors hover:text-tinta">Ver más</button>
              )}
            </div>
          </div>
          {comunes.length > 0 && (
            <Detalle resumen="¿Qué pesa más en estas alertas?">
              <ul className="flex flex-col gap-1">{comunes.map(f => <li key={f}>{f}</li>)}</ul>
            </Detalle>
          )}
          <Detalle resumen="¿Cómo llegan las alertas?">
            Spark Streaming recalcula el riesgo con cada dato nuevo, publica la alerta en Kafka y la API la empuja aquí al instante.
          </Detalle>
        </>
      )}
    </Tarjeta>
  )
}

const nombreTopico = (t: string) => t.charAt(0).toUpperCase() + t.slice(1).replaceAll('-', ' ')

/** Un color por tipo de mensaje, el mismo en el conteo y en la lista. */
const COLOR_TOPICO: Record<string, string> = { 'casos-reportados': COLOR.amarillo, clima: COLOR.azul }
const colorTopico = (t: string) => COLOR_TOPICO[t] ?? COLOR.cian

function Rechazos() {
  const resumen = useConsulta<Record<string, number>>('/api/ingesta/resumen')
  const errores = useConsulta<ErrorIngesta[]>('/api/ingesta/errores?limite=12')
  const total = Object.values(resumen.datos ?? {}).reduce((s, v) => s + v, 0)
  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo="Mensajes rechazados"
      subtitulo="Datos que se apartaron por venir fuera de rango o mal formados.">
      {errores.error ? <ErrorCarga error={errores.error} reintentar={errores.reintentar} /> : !errores.datos ? <Esqueleto className="h-64" /> : errores.datos.length === 0 ? (
        <p className="py-6 text-[0.84rem] text-tinta-2">Ninguno: todo lo que entró pasó la validación.</p>
      ) : (
        <>
          <div className="grid auto-cols-fr grid-flow-col gap-2">
            {[{ nombre: 'Total', n: total, color: COLOR.rojo }, ...Object.entries(resumen.datos ?? {}).map(([t, n]) => ({ nombre: nombreTopico(t), n, color: colorTopico(t) }))].map(c => (
              <div key={c.nombre} className="rounded-[0.8rem] px-3.5 py-3" style={{ background: `${c.color}1a` }}>
                <p className="text-[0.76rem] text-tinta-2">{c.nombre}</p>
                <p className="cifra mt-1 text-[1.6rem] font-medium leading-none tracking-[-0.03em]" style={{ color: c.color }}>{c.n}</p>
              </div>
            ))}
          </div>
          {/* Las filas se reparten todo el alto de la tarjeta */}
          <ul className="mt-2 flex flex-1 flex-col">
            {errores.datos.map((e, i) => (
              <li key={i} className="flex flex-1 items-center justify-between gap-4 border-b border-white/[0.05] py-3 text-[0.84rem] last:border-0">
                <span className="min-w-0 flex-1 text-tinta first-letter:uppercase">{e.motivo.replace(/\.0$/, '')}</span>
                <ChipColor color={colorTopico(e.topico)}>{nombreTopico(e.topico)}</ChipColor>
                <span className="w-[5.5rem] shrink-0 text-right text-[0.76rem] text-tinta-3">{haceCuanto(e.detectado)}</span>
              </li>
            ))}
          </ul>
          <Detalle resumen="Ver los mensajes originales">
            <ul className="flex flex-col gap-2">
              {errores.datos.map((e, i) => (
                <li key={i}>
                  <span style={{ color: colorTopico(e.topico) }}>{nombreTopico(e.topico)}</span>
                  <span className="mt-0.5 block break-all text-[0.74rem] text-tinta-3">{e.mensaje}</span>
                </li>
              ))}
            </ul>
          </Detalle>
        </>
      )}
    </Tarjeta>
  )
}

const COMANDOS = [
  ['/riesgo', 'Las provincias con más riesgo de dengue y de leptospirosis'],
  ['/riesgo d', 'Solo dengue (l para leptospirosis)'],
  ['/explica Guayas', 'Por qué esa provincia tiene ese riesgo'],
  ['/alertas', 'Las provincias en riesgo alto y por qué'],
  ['/suscribir', 'Recibir los avisos en ese chat'],
  ['/cancelar', 'Dejar de recibirlos'],
]

function Telegram() {
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Bot de Telegram"
      subtitulo="Los mismos datos en el teléfono: consultas al instante y un aviso cuando el riesgo sube en una provincia.">
      <div className="flex items-center gap-3 rounded-[1rem] border border-white/[0.08] bg-white/[0.03] p-3.5">
        {/* El mismo logo, en blanco, que la placa de Aviso en la landing */}
        <svg viewBox="0 0 24 24" aria-hidden className="size-11 shrink-0 text-tinta"><path d={LOGOS.telegram} fill="currentColor" /></svg>
        <div className="min-w-0 flex-1">
          <p className="text-[0.9rem] font-medium">KADI Alertas</p>
          <p className="text-[0.78rem] text-tinta-3">@kadi_alertas_bot</p>
        </div>
        <a href="https://t.me/kadi_alertas_bot" target="_blank" rel="noreferrer"
          className="flex h-9 items-center gap-1.5 rounded-full bg-tinta px-4 text-[0.76rem] font-medium text-negro transition-transform hover:-translate-y-px">
          Abrir <Icono d={ICONOS.flecha} className="size-3.5" grosor={1.8} />
        </a>
      </div>
      {/* En la computadora: el QR abre el bot en el teléfono */}
      <div className="mt-3 hidden items-center gap-3.5 rounded-[1rem] border border-white/[0.08] bg-white/[0.03] p-3.5 lg:flex">
        <QrTelegram className="size-24 shrink-0" />
        <p className="text-[0.8rem] leading-relaxed text-tinta-2">Escanea con el teléfono para abrir el bot y escribir /suscribir.</p>
      </div>
      <ul className="mt-2 flex flex-1 flex-col">
        {COMANDOS.map(([c, d]) => (
          <li key={c} className="flex flex-1 items-center gap-3 border-b border-white/[0.05] py-2.5 last:border-0">
            <span className="w-[8.5rem] shrink-0 text-[0.8rem] font-medium text-tinta">{c}</span>
            <span className="text-[0.78rem] text-tinta-2">{d}</span>
          </li>
        ))}
      </ul>
    </Tarjeta>
  )
}

export default function Alertas() {
  const { enfermedad } = useTablero()
  const historial = useConsulta<Alerta[]>('/api/alertas?limite=500')
  const [foco, setFoco] = useState<string | null>(null)
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <Pulso historial={historial.datos} foco={foco} setFoco={setFoco} />
      <Historial key={enfermedad} historial={historial.datos} error={historial.error} reintentar={historial.reintentar} foco={foco} setFoco={setFoco} />
      <Rechazos />
      <Telegram />
    </div>
  )
}
