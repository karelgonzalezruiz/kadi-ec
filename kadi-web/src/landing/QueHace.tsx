import { motion } from 'motion/react'
import { type ReactNode, useId } from 'react'
import { IconoPdf } from '../componentes/marca/IconoPdf'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { numero, porcentaje } from '../datos/formato'
import { casosPorAnio, curvaPronostico, temasDelModelo } from '../datos/resumen'
import type { DetalleProvincia, PesoVariable, RiesgoProvincia } from '../datos/tipos'
import { COLOR_NIVEL } from '../dashboard/graficos/util'

const TEXTO = '#FFFFFF'
const TENUE = 'rgb(255 255 255 / 0.28)'
const MUY_TENUE = 'rgb(255 255 255 / 0.12)'
const MEDIO = 'rgb(255 255 255 / 0.62)'
const SANS = { fontFamily: 'var(--font-texto)' }

function Tarjeta({ titulo, texto, ancha = false, indice, children }: {
  titulo: string; texto: string; ancha?: boolean; indice: number; children: ReactNode
}) {
  return (
    <motion.article initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.25 }} transition={{ delay: (indice % 4) * 0.08, duration: 0.7, ease: [0.22, 1, 0.36, 1] }}
      className={`tarjeta group flex flex-col ${ancha ? 'sm:col-span-2' : ''}`}>
      <div className="relative m-2 mb-0 h-[clamp(190px,13vw,340px)] overflow-hidden rounded-[1rem] bg-[radial-gradient(120%_90%_at_50%_0%,rgb(255_255_255/0.05),rgb(255_255_255/0.01)_60%)]">
        {children}
      </div>
      <div className="p-6 pt-5 2xl:p-8 2xl:pt-6">
        <h3 className="text-[16px] font-medium text-texto 2xl:text-[19px]">{titulo}</h3>
        <p className="mt-2 text-[14px] leading-relaxed text-texto-2 2xl:text-[16.5px]">{texto}</p>
      </div>
    </motion.article>
  )
}

function Lienzo({ children, vista = '0 0 400 200' }: { children: ReactNode; vista?: string }) {
  return <svg viewBox={vista} className="absolute inset-0 h-full w-full" aria-hidden>{children}</svg>
}

/**
 * Pronóstico de la provincia con más riesgo: la línea continua es lo que KADI había dicho para cada semana pasada y la
 * punteada, en la zona sombreada, lo que dice hoy a 2, 3 y 4 semanas.
 */
function Pronostico({ top, detalle }: { top?: RiesgoProvincia; detalle?: DetalleProvincia }) {
  if (!top || !detalle) return null
  const { pasado, futuro } = curvaPronostico(detalle, top.horizonte)
  const color = COLOR_NIVEL[top.nivel]
  const [IZQ, DER] = [72, 776]
  const paso = (DER - IZQ) / (pasado.length - 1 + Math.max(...futuro.map(f => f.horizonte)))
  const hoy = IZQ + (pasado.length - 1) * paso
  const y = (p: number) => 160 - p * 108
  const linea = pasado.map((p, i) => `${IZQ + i * paso},${y(p)}`)
  const puntos = futuro.map(f => ({ ...f, x: hoy + f.horizonte * paso, y: y(f.probabilidad) }))
  const principal = puntos.find(f => f.horizonte === top.horizonte)
  const ancho = top.provincia.length * 8.4 + 70
  return (
    <Lienzo vista="0 0 820 200">
      <rect x={hoy} y="20" width={DER - hoy + 14} height="140" fill="rgb(255 255 255 / 0.035)" />
      <line x1={hoy} y1="20" x2={hoy} y2="160" stroke={TENUE} strokeDasharray="2 4" />
      {[0, 0.5, 1].map(p => (
        <g key={p}>
          <line x1={IZQ} x2={DER + 14} y1={y(p)} y2={y(p)} stroke={MUY_TENUE} />
          <text x={IZQ - 12} y={y(p) + 4.5} textAnchor="end" fontSize="13" fill={MEDIO} style={SANS} className="max-sm:hidden">{p * 100} %</text>
        </g>
      ))}
      <polyline points={linea.join(' ')} fill="none" stroke={TEXTO} strokeWidth="1.8" strokeLinejoin="round" />
      <polyline points={[linea.at(-1), ...puntos.map(p => `${p.x},${p.y}`)].join(' ')} fill="none" stroke={color} strokeWidth="1.8" strokeDasharray="4 4"
        className="transition-[stroke-dashoffset] duration-[1.2s] group-hover:[stroke-dashoffset:-24]" />
      {puntos.map(p => (
        <g key={p.horizonte}>
          <circle cx={p.x} cy={p.y} r={p === principal ? 4.5 : 3} fill={color} />
          <text x={p.x} y="180" textAnchor="middle" fontSize="13" fill={MEDIO} style={SANS} className="max-sm:hidden">{p.horizonte}</text>
        </g>
      ))}
      <text x={hoy - 4} y="180" textAnchor="middle" fontSize="13" fill={MEDIO} style={SANS} className="max-sm:hidden">Semanas</text>
      {principal && (
        <>
          <circle cx={principal.x} cy={principal.y} r="9" fill="none" stroke={color} opacity=".35" className="animate-[late_2.6s_ease-in-out_infinite]" />
          <g transform={`translate(${Math.min(principal.x - ancho / 2, 812 - ancho)},${Math.max(6, principal.y - 48)})`}>
            <rect width={ancho} height="30" rx="15" fill={TEXTO} />
            <text x={ancho / 2} y="20" textAnchor="middle" fontSize="15" fontWeight="500" fill="#000000" style={SANS}>
              {top.provincia} {porcentaje(top.probabilidad)}
            </text>
          </g>
        </>
      )}
    </Lienzo>
  )
}

function Ranking({ filas }: { filas: RiesgoProvincia[] }) {
  return (
    <Lienzo>
      {filas.map((r, i) => (
        <g key={r.cod_provincia} transform={`translate(40,${48 + i * 44})`}
          className="transition-transform duration-500 group-hover:translate-x-[6px]" style={{ transitionDelay: `${i * 60}ms` }}>
          <text y="4" fontSize="15" fill={TEXTO} style={SANS}>{r.provincia}</text>
          <line x1="0" x2="320" y1="17" y2="17" stroke={MUY_TENUE} strokeWidth="2.5" />
          <line x1="0" x2={320 * r.probabilidad} y1="17" y2="17" stroke={COLOR_NIVEL[r.nivel]} strokeWidth="2.5" />
          <text x="320" y="4" textAnchor="end" fontSize="15" fontWeight="500" fill={TEXTO} style={SANS}>{porcentaje(r.probabilidad)}</text>
        </g>
      ))}
    </Lienzo>
  )
}

/** Qué parte del pronóstico de dengue depende de cada tema, según los coeficientes del modelo. */
function PorQue({ pesos }: { pesos?: PesoVariable[] }) {
  if (!pesos) return null
  const temas = temasDelModelo(pesos)
  return (
    <Lienzo>
      {temas.map(({ nombre, peso }, i) => {
        const largo = (peso / temas[0].peso) * 150
        return (
          <g key={nombre} transform={`translate(0,${28 + i * 31})`}>
            <text x="40" y="14" fontSize="14" fill={TEXTO} style={SANS}>{nombre}</text>
            <rect x="172" y="6" width="150" height="7" rx="1" fill="rgb(255 255 255 / 0.06)" />
            <rect x="172" y="6" width={largo} height="7" rx="1" fill={`rgb(255 255 255 / ${1 - i * 0.16})`}
              className="origin-[172px_0] group-hover:animate-[crece-x_0.8s_var(--ease-salida)_both]" style={{ animationDelay: `${i * 80}ms` }} />
            <text x="366" y="14" textAnchor="end" fontSize="14" fill={TEXTO} style={SANS}>{Math.round(peso * 100)} %</text>
          </g>
        )
      })}
    </Lienzo>
  )
}

function Simulador() {
  return (
    <Lienzo>
      <text x="40" y="60" fontSize="14" fill={MEDIO} style={SANS}>Lluvia de la semana</text>
      <line x1="40" x2="360" y1="84" y2="84" stroke={MUY_TENUE} strokeWidth="3" strokeLinecap="round" />
      <g className="transition-transform duration-700 ease-out group-hover:translate-x-[110px]">
        <line x1="40" x2="170" y1="84" y2="84" stroke={TEXTO} strokeWidth="3" strokeLinecap="round" />
        <circle cx="170" cy="84" r="9" fill={TEXTO} />
      </g>
      <text x="40" y="128" fontSize="14" fill={MEDIO} style={SANS}>Probabilidad</text>
      <text x="40" y="166" fontSize="34" fontWeight="500" letterSpacing="-1" fill={TEXTO} style={SANS}
        className="transition-opacity duration-300 group-hover:opacity-0">52 %</text>
      <text x="40" y="166" fontSize="34" fontWeight="500" letterSpacing="-1" fill="var(--color-riesgo-alto)" style={SANS}
        className="opacity-0 transition-opacity duration-300 group-hover:opacity-100">71 %</text>
    </Lienzo>
  )
}

function Chat({ top }: { top: RiesgoProvincia[] }) {
  const respuesta = top.length >= 2
    ? `${top[0].provincia} (${porcentaje(top[0].probabilidad)}) y ${top[1].provincia} (${porcentaje(top[1].probabilidad)}).`
    : 'Consultando el pronóstico…'
  return (
    <div className="absolute inset-0 flex flex-col justify-center gap-3 px-[8%] text-[13px] 2xl:text-[15.5px]">
      <p className="self-end rounded-[14px] rounded-br-[3px] bg-boton px-4 py-2.5 text-fondo">¿Qué provincias tienen más riesgo de dengue?</p>
      <p className="max-w-[85%] rounded-[14px] rounded-bl-[3px] border border-white/10 bg-white/[0.05] px-4 py-2.5 text-texto-2 transition-colors duration-300 group-hover:text-texto">
        {respuesta}
      </p>
    </div>
  )
}

function Alertas({ top }: { top: RiesgoProvincia[] }) {
  return (
    <div className="absolute inset-0 flex flex-col justify-center gap-2 px-[10%]">
      {top.slice(0, 3).map((r, i) => (
        <div key={r.cod_provincia} style={{ transitionDelay: `${i * 70}ms` }}
          className="flex items-center gap-3 border-b border-white/[0.08] pb-2.5 text-[13.5px] text-texto-2 transition-transform duration-500 group-hover:translate-y-[-4px] 2xl:text-[15.5px]">
          <span className={`size-1.5 rounded-full ${i === 0 ? 'animate-[late_1.6s_ease-in-out_infinite]' : ''}`} style={{ background: COLOR_NIVEL[r.nivel] }} />
          <span className="text-texto">{r.provincia}</span>
          <span className="ml-auto">Dengue · {porcentaje(r.probabilidad)}</span>
        </div>
      ))}
    </div>
  )
}

/** Casos de dengue de la provincia con más riesgo, año por año; en rojo, el año en curso. */
function Historial({ detalle, semana }: { detalle?: DetalleProvincia; semana?: number }) {
  const id = useId()
  const anios = detalle ? casosPorAnio(detalle.serie) : []
  if (!detalle || anios.length < 2) return null
  const [PISO, ALTO, HUECO] = [168, 92, 8]
  const ancho = (320 - HUECO * (anios.length - 1)) / anios.length
  const max = Math.max(1, ...anios.map(a => a.casos))
  return (
    <Lienzo>
      <defs>
        <linearGradient id={id} x1="0" x2="0" y1={PISO - ALTO} y2={PISO} gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#FFFFFF" /><stop offset="1" stopColor="#6E6E6E" />
        </linearGradient>
      </defs>
      <text x="40" y="34" fontSize="15" fill={TEXTO} style={SANS}>Dengue en {detalle.provincia}</text>
      {semana && <text x="360" y="34" textAnchor="end" fontSize="12.5" fill={MEDIO} style={SANS}>Hasta la semana {semana}</text>}
      {anios.map((a, i) => {
        const x = 40 + i * (ancho + HUECO)
        const alto = (a.casos / max) * ALTO
        const actual = i === anios.length - 1
        const retraso = { animationDelay: `${i * 70}ms` }
        return (
          <g key={a.anio}>
            <rect x={x} y={PISO - alto} width={ancho} height={alto} rx="1.5" fill={actual ? 'var(--color-riesgo-alto)' : `url(#${id})`}
              className="origin-[0_168px] group-hover:animate-[crece-y_0.8s_var(--ease-salida)_both]" style={retraso} />
            <text x={x + ancho / 2} y={PISO - alto - 6} textAnchor="middle" fontSize="11.5" fill={actual ? TEXTO : MEDIO}
              className="group-hover:animate-[aparece-cifra_0.8s_ease-out_both]" style={{ ...SANS, ...retraso }}>{numero(a.casos)}</text>
            <text x={x + ancho / 2} y={PISO + 17} textAnchor="middle" fontSize="11.5" fill={actual ? TEXTO : MEDIO} style={SANS}>{a.anio}</text>
          </g>
        )
      })}
    </Lienzo>
  )
}

function Boletin() {
  return (
    <div className="absolute inset-0 grid place-items-center">
      <IconoPdf className="h-[78%] transition-transform duration-500 ease-salida group-hover:-translate-y-1.5" />
    </div>
  )
}

export function Telegram({ top }: { top?: RiesgoProvincia }) {
  return (
    <div className="absolute inset-0 flex flex-col justify-center gap-3 px-[8%] text-[13px] 2xl:text-[15.5px]">
      <p className="self-end rounded-full border border-white/10 bg-white/[0.04] px-3.5 py-1.5 text-texto-2">/suscribir</p>
      <div className="max-w-[88%] rounded-[14px] rounded-bl-[3px] border border-white/10 bg-white/[0.05] px-4 py-3 transition-transform duration-500 group-hover:-translate-y-1">
        <p className="flex items-center gap-2.5 text-texto-2">
          <span className="size-2 shrink-0 rounded-full" style={{ background: COLOR_NIVEL[top?.nivel ?? 'alto'] }} />
          <span>
          {top ? <>Riesgo <span className="text-texto">{top.nivel}</span> de dengue en <span className="text-texto">{top.provincia}</span>: {porcentaje(top.probabilidad)}.</>
            : 'Alerta de riesgo alto.'}
          </span>
        </p>
      </div>
    </div>
  )
}

/** Las nueve capacidades del sistema, cada una con una maqueta pequeña que se mueve al pasar el mouse. */
export function QueHace() {
  const datos = useDatosLanding()
  const top = datos ? [...datos.riesgo.dengue].sort((a, b) => a.ranking - b.ranking) : []
  const tarjetas = [
    { titulo: 'Pronóstico a 2, 3 y 4 semanas', texto: 'Probabilidad de brote para cada provincia, con tiempo para fumigar, abastecer y avisar.', ancha: true, maqueta: <Pronostico top={top[0]} detalle={datos?.detalle} /> },
    { titulo: 'Ranking de intervención', texto: 'Las 24 provincias ordenadas por riesgo, para decidir dónde ir primero.', maqueta: <Ranking filas={top.slice(0, 3)} /> },
    { titulo: 'Por qué ese riesgo', texto: 'Cuánto pesa cada dato en el pronóstico, y la explicación de cada provincia en el dashboard.', maqueta: <PorQue pesos={datos?.pesos} /> },
    { titulo: 'Simulador «¿y si llueve?»', texto: 'Cambia la lluvia o los casos y mira cómo se mueve la probabilidad.', maqueta: <Simulador /> },
    { titulo: 'Chat con IA local', texto: 'Pregunta en español por el riesgo, los casos o las alertas. Responde con los datos, sin salir del equipo.', ancha: true, maqueta: <Chat top={top} /> },
    { titulo: 'Alertas en vivo', texto: 'Cada semana nueva entra por Kafka y las alertas llegan en segundos.', maqueta: <Alertas top={top} /> },
    { titulo: 'Boletín semanal en PDF', texto: 'Mapa, ranking y recomendaciones en un documento listo para imprimir o enviar.', maqueta: <Boletin /> },
    { titulo: 'Historial desde 2020', texto: 'Los casos de cada provincia, año por año, para saber si este va peor que los anteriores.', maqueta: <Historial detalle={datos?.detalle} semana={datos?.riesgo.dengue[0]?.semana} /> },
    { titulo: 'Avisos por Telegram', texto: 'Suscríbete al bot y recibe en el teléfono las alertas de tu provincia.', ancha: true, maqueta: <Telegram top={top[0]} /> },
  ]
  return (
    <Seccion id="que-hace">
      <Encabezado numero="02" nombre="Qué hace">Todo lo que necesita una brigada para llegar antes</Encabezado>
      <div className="mt-16 grid grid-flow-dense grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4 2xl:gap-5">
        {tarjetas.map((t, i) => (
          <Tarjeta key={t.titulo} titulo={t.titulo} texto={t.texto} ancha={t.ancha} indice={i}>{t.maqueta}</Tarjeta>
        ))}
      </div>
    </Seccion>
  )
}
