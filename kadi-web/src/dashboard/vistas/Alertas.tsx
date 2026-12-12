import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { Icono, ICONOS } from '../componentes/Icono'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { Alerta, Enfermedad, ErrorIngesta, Estado, Nivel } from '../datos/tipos'
import { useTablero } from '../estado'
import { Cifra } from '../graficos/Cifra'
import { COLOR, COLOR_NIVEL, haceCuanto, NIVELES, NOMBRE_NIVEL } from '../graficos/util'

const fecha = new Intl.DateTimeFormat('es-EC', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
const cuando = (a: Alerta) => a.recibida ?? a.generado
const claveAlerta = (a: Alerta) => `${a.cod_prov}|${a.enfermedad}|${a.anio}|${a.semana_epi}|${a.horizonte_semanas}|${cuando(a)}`
const NOMBRE_ENF: Record<Enfermedad, string> = { dengue: 'Dengue', leptospirosis: 'Leptospirosis' }

function ChipNivel({ nivel }: { nivel: Nivel }) {
  return (
    <span className="mono inline-flex items-center gap-1.5 rounded-full px-2 py-0.5 text-[0.66rem]" style={{ color: COLOR_NIVEL[nivel], background: `${COLOR_NIVEL[nivel]}1a` }}>
      <span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[nivel] }} />{NOMBRE_NIVEL[nivel]}
    </span>
  )
}

/** Reloj que avanza cada 30 s para que «hace X min» se mantenga al día. */
function useAhora() {
  const [ahora, setAhora] = useState(() => Date.now())
  useEffect(() => {
    const reloj = setInterval(() => setAhora(Date.now()), 30_000)
    return () => clearInterval(reloj)
  }, [])
  return ahora
}

function Feed({ historial }: { historial: Alerta[] | undefined }) {
  const { enVivo, elegirProvincia, enfermedad } = useTablero()
  const ahora = useAhora()
  const nuevas = new Set(enVivo.alertas.map(claveAlerta))
  const todas = useMemo(() => {
    const vistas = new Set<string>()
    return [...enVivo.alertas, ...(historial ?? [])].filter(a => { const k = claveAlerta(a); if (a.enfermedad !== enfermedad || vistas.has(k)) return false; vistas.add(k); return true }).slice(0, 8)
  }, [enVivo.alertas, historial, enfermedad])

  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo="Alertas en vivo"
      subtitulo="Cada alerta llega desde Spark Streaming por el tópico alertas-riesgo de Kafka y entra aquí al instante."
      accion={
        <span className="mono flex items-center gap-2 rounded-full border border-white/[0.08] px-3 py-1 text-[0.68rem] text-tinta-2">
          <span className="relative flex size-2">
            {enVivo.conectado && <span className="absolute inset-0 animate-ping rounded-full bg-verde opacity-60" />}
            <span className={`relative size-2 rounded-full ${enVivo.conectado ? 'bg-verde' : 'bg-tinta-3'}`} />
          </span>
          {enVivo.conectado ? 'WebSocket conectado' : 'Reconectando…'}
        </span>
      }>
      {enVivo.alertas.length === 0 && (
        <p className="mb-3 rounded-[0.8rem] border border-white/[0.06] bg-white/[0.02] px-4 py-3 text-[0.78rem] text-tinta-3">
          Todavía no llegan alertas nuevas en esta sesión. Abajo, las últimas que guardó la API; las nuevas aparecerán arriba con una marca.
        </p>
      )}
      {!historial ? <Esqueleto className="h-96" /> : (
        <ul className="flex flex-col">
          <AnimatePresence initial={false}>
            {todas.map(a => {
              const nueva = nuevas.has(claveAlerta(a))
              return (
                <motion.li key={claveAlerta(a)} layout initial={{ opacity: 0, y: -12, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0 }}
                  transition={{ type: 'spring', duration: 0.5, bounce: 0.15 }}
                  className="grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-4 border-b border-white/[0.05] py-3 last:border-0">
                  <span className="relative grid size-9 place-items-center rounded-full border border-white/[0.08] bg-white/[0.03]">
                    <span className="size-2.5 rounded-full" style={{ background: COLOR_NIVEL[a.nivel], boxShadow: `0 0 12px ${COLOR_NIVEL[a.nivel]}` }} />
                  </span>
                  <div className="min-w-0">
                    <p className="flex flex-wrap items-center gap-x-2 text-[0.84rem]">
                      <button type="button" onClick={() => elegirProvincia(a.cod_prov, true)} className="font-medium text-tinta hover:underline">{a.provincia}</button>
                      <span className="text-tinta-3">semana {a.semana_epi} · a {a.horizonte_semanas} sem</span>
                      {nueva && <span className="mono rounded-full bg-azul/15 px-1.5 py-px text-[0.6rem] text-azul">nueva</span>}
                    </p>
                    <p className="mono mt-1 truncate text-[0.66rem] text-tinta-3">{a.factores.slice(0, 3).join(' · ')}</p>
                  </div>
                  <div className="text-right">
                    <p className="cifra text-[0.95rem] text-tinta">{porcentaje(a.probabilidad)}</p>
                    <p className="text-[0.66rem] text-tinta-3">{haceCuanto(cuando(a), ahora)}</p>
                  </div>
                </motion.li>
              )
            })}
          </AnimatePresence>
        </ul>
      )}
    </Tarjeta>
  )
}

/** Barras de las últimas alertas en orden de llegada; la más nueva brilla (como un explorador de bloques). */
function Pulso({ historial }: { historial: Alerta[] | undefined }) {
  const { enVivo, enfermedad } = useTablero()
  const estado = useConsulta<Estado>('/api/estado')
  const propias = (historial ?? []).filter(a => a.enfermedad === enfermedad)
  const ultimas = [...enVivo.alertas.filter(a => a.enfermedad === enfermedad), ...propias].slice(0, 36).reverse()
  const conteo = (n: Nivel) => propias.filter(a => a.nivel === n).length
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Pulso de alertas" subtitulo="Las últimas 36 alertas en orden de llegada; la altura es la probabilidad.">
      <div className="flex items-end justify-between gap-4">
        <div>
          <Cifra valor={(estado.datos?.alertas_registradas ?? 0) + enVivo.alertas.length} formato={v => numero(Math.round(v))} className="text-[2.4rem] font-medium leading-none tracking-[-0.04em]" />
          <p className="mt-1.5 text-[0.74rem] text-tinta-3">alertas guardadas · última {haceCuanto(enVivo.alertas[0]?.recibida ?? estado.datos?.ultima_alerta)}</p>
        </div>
      </div>
      <div className="mt-6 flex min-h-52 flex-1 items-end gap-[3px]">
        {ultimas.map((a, i) => {
          const ultima = i === ultimas.length - 1
          return (
            <motion.span key={claveAlerta(a)} layout className="flex-1 rounded-t-[3px]"
              style={{ background: COLOR_NIVEL[a.nivel], boxShadow: ultima ? `0 0 16px ${COLOR_NIVEL[a.nivel]}` : undefined, originY: 1 }}
              initial={{ scaleY: 0 }} animate={{ scaleY: 1, height: `${Math.max(4, a.probabilidad * 100)}%` }}
              transition={{ duration: 0.5, delay: i * 0.012 }} title={`${a.provincia}: ${porcentaje(a.probabilidad)}`} />
          )
        })}
      </div>
      <div className="mt-5 grid grid-cols-3 gap-2">
        {NIVELES.map(n => (
          <div key={n} className="rounded-[0.8rem] border border-white/[0.06] bg-white/[0.02] px-3 py-2.5">
            <p className="flex items-center gap-1.5 text-[0.7rem] text-tinta-3"><span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[n] }} />{NOMBRE_NIVEL[n]}</p>
            <p className="cifra mt-1 text-[1.1rem] text-tinta">{conteo(n)}</p>
          </div>
        ))}
      </div>
      <p className="mt-2 text-[0.68rem] text-tinta-3">Conteo de las últimas {propias.length} alertas de {NOMBRE_ENF[enfermedad].toLowerCase()}.</p>
    </Tarjeta>
  )
}

const POR_PAGINA = 12

function Historial({ historial, error, reintentar }: { historial: Alerta[] | undefined; error?: Error; reintentar: () => void }) {
  const { elegirProvincia, enfermedad } = useTablero()
  const [nivel, setNivel] = useState<Nivel | null>(null)
  const [cuantas, setCuantas] = useState(POR_PAGINA)
  const filtradas = (historial ?? []).filter(a => a.enfermedad === enfermedad && (!nivel || a.nivel === nivel))
  const chip = (activo: boolean, texto: string, alClic: () => void, color?: string) => (
    <button key={texto} type="button" onClick={alClic} aria-pressed={activo}
      className={`flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[0.72rem] transition-colors ${activo ? 'border-white/25 bg-white/[0.08] text-tinta' : 'border-white/[0.08] text-tinta-3 hover:text-tinta'}`}>
      {color && <span className="size-1.5 rounded-full" style={{ background: color }} />}{texto}
    </button>
  )
  return (
    <Tarjeta className="col-span-12" titulo="Historial de alertas" subtitulo={`Las alertas de ${NOMBRE_ENF[enfermedad].toLowerCase()} que recibió la API, de la más reciente a la más antigua.`}
      accion={
        <div className="flex flex-wrap justify-end gap-1.5">
          {chip(!nivel, 'Todos', () => setNivel(null))}
          {NIVELES.map(n => chip(nivel === n, NOMBRE_NIVEL[n], () => setNivel(nivel === n ? null : n), COLOR_NIVEL[n]))}
        </div>
      }>
      {error ? <ErrorCarga error={error} reintentar={reintentar} /> : !historial ? <Esqueleto className="h-80" /> : (
        <>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[46rem] text-left text-[0.8rem]">
              <thead>
                <tr className="mono border-b border-white/[0.07] text-[0.66rem] uppercase tracking-[0.06em] text-tinta-3">
                  {['Recibida', 'Provincia', 'Semana', 'Anticipación', 'Probabilidad', 'Nivel', 'Lo que más pesa'].map((t, i) => (
                    <th key={t} className={`py-2.5 pr-4 font-normal ${i >= 2 && i <= 5 ? 'text-center' : ''}`}>{t}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {filtradas.slice(0, cuantas).map(a => (
                  <tr key={claveAlerta(a)} className="border-b border-white/[0.04] transition-colors last:border-0 hover:bg-white/[0.02]">
                    <td className="cifra py-2.5 pr-4 text-tinta-3">{fecha.format(new Date(cuando(a)))}</td>
                    <td className="py-2.5 pr-4"><button type="button" onClick={() => elegirProvincia(a.cod_prov, true)} className="text-tinta hover:underline">{a.provincia}</button></td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta-2">{a.semana_epi} · {a.anio}</td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta-2">{a.horizonte_semanas} sem</td>
                    <td className="cifra py-2.5 pr-4 text-center text-tinta">{porcentaje(a.probabilidad)}</td>
                    <td className="py-2.5 pr-4 text-center"><ChipNivel nivel={a.nivel} /></td>
                    <td className="mono max-w-[16rem] truncate py-2.5 text-[0.68rem] text-tinta-3" title={a.factores.join(', ')}>{a.factores.slice(0, 2).join(' · ')}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="mt-3 flex items-center justify-between text-[0.74rem] text-tinta-3">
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
        </>
      )}
    </Tarjeta>
  )
}

function Rechazos() {
  const resumen = useConsulta<Record<string, number>>('/api/ingesta/resumen')
  const errores = useConsulta<ErrorIngesta[]>('/api/ingesta/errores?limite=12')
  const total = Object.values(resumen.datos ?? {}).reduce((s, v) => s + v, 0)
  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo="Mensajes rechazados"
      subtitulo="Lo que el streaming apartó a la cola de errores (ingesta-errores) porque venía fuera de rango o mal formado."
    >
      {errores.error ? <ErrorCarga error={errores.error} reintentar={errores.reintentar} /> : !errores.datos ? <Esqueleto className="h-64" /> : errores.datos.length === 0 ? (
        <p className="py-6 text-[0.84rem] text-tinta-2">Ningún mensaje rechazado: todo lo que entró a Kafka pasó la validación.</p>
      ) : (
        <>
          <div className="mb-4 grid grid-cols-3 gap-2">
            {[['Rechazados', total], ...Object.entries(resumen.datos ?? {})].map(([t, n]) => (
              <div key={t} className="rounded-[0.8rem] border border-white/[0.06] bg-white/[0.02] px-3.5 py-3">
                <p className="text-[0.7rem] text-tinta-3">{t}</p>
                <p className="cifra mt-1 text-[1.4rem] font-medium leading-none tracking-[-0.03em] text-tinta">{n}</p>
              </div>
            ))}
          </div>
          <ul className="flex flex-1 flex-col justify-between gap-2">
            {errores.datos.map((e, i) => (
              <li key={i} className="grid grid-cols-[auto_minmax(0,1fr)_auto] items-start gap-3 rounded-[0.8rem] border border-white/[0.06] bg-white/[0.02] px-3.5 py-3">
                <span className="mono mt-0.5 rounded-full bg-amarillo/12 px-2 py-0.5 text-[0.64rem] text-amarillo">{e.topico}</span>
                <div className="min-w-0">
                  <p className="text-[0.8rem] text-tinta first-letter:uppercase">{e.motivo}</p>
                  <p className="mono mt-1 truncate text-[0.66rem] text-tinta-3" title={e.mensaje}>{e.mensaje}</p>
                </div>
                <span className="text-right text-[0.68rem] text-tinta-3">{haceCuanto(e.detectado)}<br /><span className="mono">{e.origen}</span></span>
              </li>
            ))}
          </ul>
        </>
      )}
    </Tarjeta>
  )
}

const COMANDOS = [
  ['/riesgo', 'las provincias con más riesgo de dengue y de leptospirosis'],
  ['/riesgo d', 'solo dengue (l para leptospirosis)'],
  ['/explica Guayas', 'por qué esa provincia tiene ese riesgo'],
  ['/alertas', 'las provincias en riesgo alto y por qué'],
  ['/suscribir', 'recibir los avisos en ese chat'],
  ['/cancelar', 'dejar de recibirlos'],
]

function Telegram() {
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Bot de Telegram"
      subtitulo="Los mismos datos en el teléfono: consultas al instante y un aviso cuando el riesgo sube en una provincia.">
      <div className="flex items-center gap-3 rounded-[1rem] border border-white/[0.08] bg-white/[0.03] p-3.5">
        <span className="grid size-11 place-items-center rounded-full text-white" style={{ background: COLOR.azul }}>
          <Icono d={ICONOS.telegram} className="size-5" grosor={1.5} />
        </span>
        <div className="min-w-0 flex-1">
          <p className="text-[0.9rem] font-medium">KADI Alertas</p>
          <p className="mono text-[0.7rem] text-tinta-3">@kadi_alertas_bot</p>
        </div>
        <a href="https://t.me/kadi_alertas_bot" target="_blank" rel="noreferrer"
          className="flex h-9 items-center gap-1.5 rounded-full bg-tinta px-4 text-[0.76rem] font-medium text-negro transition-transform hover:-translate-y-px">
          Abrir <Icono d={ICONOS.flecha} className="size-3.5" grosor={1.8} />
        </a>
      </div>
      <ul className="mt-4 flex flex-1 flex-col justify-between">
        {COMANDOS.map(([c, d]) => (
          <li key={c} className="flex items-baseline gap-3 border-b border-white/[0.05] py-2.5 last:border-0">
            <span className="mono w-[8.5rem] shrink-0 text-[0.74rem] text-tinta">{c}</span>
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
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <Feed historial={historial.datos} />
      <Pulso historial={historial.datos} />
      <Historial key={enfermedad} historial={historial.datos} error={historial.error} reintentar={historial.reintentar} />
      <Rechazos />
      <Telegram />
    </div>
  )
}
