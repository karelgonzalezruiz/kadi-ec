import { motion } from 'motion/react'
import type { ReactNode } from 'react'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { porcentaje } from '../datos/formato'
import type { DetalleProvincia, RiesgoProvincia } from '../datos/tipos'
import { COLOR_NIVEL } from '../dashboard/graficos/util'
import { CaratulaBoletin } from './CaratulaBoletin'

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

function Pronostico({ top }: { top?: RiesgoProvincia }) {
  // Forma ilustrativa: semanas pasadas (línea continua) y pronóstico (punteada, en la zona sombreada).
  const pasado = 'M40,152 C120,150 160,118 220,128 C280,138 320,108 380,112 C440,116 490,98 560,92'
  const futuro = 'M560,92 C620,88 670,70 720,46'
  return (
    <Lienzo vista="0 0 820 200">
      <rect x="560" y="20" width="220" height="160" fill="rgb(255 255 255 / 0.035)" />
      <line x1="560" y1="20" x2="560" y2="180" stroke={TENUE} strokeDasharray="2 4" />
      {[60, 100, 140].map(y => <line key={y} x1="40" x2="780" y1={y} y2={y} stroke={MUY_TENUE} />)}
      <path d={pasado} fill="none" stroke={TEXTO} strokeWidth="1.6" />
      <path d={futuro} fill="none" stroke={top ? COLOR_NIVEL[top.nivel] : TEXTO} strokeWidth="1.6" strokeDasharray="4 4"
        className="transition-[stroke-dashoffset] duration-[1.2s] group-hover:[stroke-dashoffset:-24]" />
      <circle cx="720" cy="46" r="4.5" fill={top ? COLOR_NIVEL[top.nivel] : TEXTO} />
      <circle cx="720" cy="46" r="9" fill="none" stroke={top ? COLOR_NIVEL[top.nivel] : TEXTO} opacity=".35"
        className="animate-[late_2.6s_ease-in-out_infinite]" />
      {top && (
        <g transform={`translate(${704 - (top.provincia.length * 8.4 + 70)},6)`}>
          <rect width={top.provincia.length * 8.4 + 70} height="30" rx="15" fill={TEXTO} />
          <text x={(top.provincia.length * 8.4 + 70) / 2} y="20" textAnchor="middle" fontSize="15" fontWeight="500" fill="#000000" style={SANS}>
            {top.provincia} {porcentaje(top.probabilidad)}
          </text>
        </g>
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

function PorQue() {
  const aportes = [['Casos recientes', 0.42], ['Semanas desde el brote', 0.28], ['Provincias vecinas', 0.18], ['Lluvia acumulada', 0.12], ['Humedad', -0.08]] as const
  return (
    <Lienzo>
      <line x1="200" x2="200" y1="24" y2="184" stroke={TENUE} />
      {aportes.map(([nombre, peso], i) => {
        const largo = Math.abs(peso) * 300
        return (
          <g key={nombre} transform={`translate(0,${38 + i * 30})`}>
            <text x={peso > 0 ? 192 : 208} y="15" textAnchor={peso > 0 ? 'end' : 'start'} fontSize="13" fill={MEDIO} style={SANS}>
              {nombre}
            </text>
            <rect x={peso > 0 ? 200 : 200 - largo} y="8" width={largo} height="6" fill={peso > 0 ? TEXTO : TENUE}
              className="origin-[200px_11px] scale-x-[0.65] transition-transform duration-700 group-hover:scale-x-100" />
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

/** Medio año de casos y lluvia de la provincia con más riesgo, como en la sección Provincia del dashboard. */
function Historial({ detalle }: { detalle?: DetalleProvincia }) {
  const serie = detalle?.serie.slice(-26) ?? []
  if (!detalle || serie.length < 2) return null
  const paso = 320 / serie.length
  const maxCasos = Math.max(1, ...serie.map(p => Math.max(p.casos, p.umbral)))
  const maxLluvia = Math.max(1, ...serie.map(p => p.lluvia_mm ?? 0))
  const x = (i: number) => 40 + (i + 0.5) * paso
  const linea = (valor: (p: (typeof serie)[number]) => number) => serie.map((p, i) => `${x(i)},${valor(p)}`).join(' ')
  return (
    <Lienzo>
      <text x="40" y="38" fontSize="15" fill={TEXTO} style={SANS}>{detalle.provincia}</text>
      <text x="360" y="38" textAnchor="end" fontSize="13" fill={MEDIO} style={SANS}>Casos y <tspan fill="var(--color-azul)">lluvia</tspan></text>
      {/* Las barras y el umbral crecen juntos al pasar el mouse: la comparación siempre es correcta */}
      <g className="origin-[0_172px] scale-y-[0.85] transition-transform duration-700 ease-salida group-hover:scale-y-100">
      {serie.map((p, i) => {
        const alto = Math.max(1.5, (p.casos / maxCasos) * 112)
        return (
          <rect key={i} x={x(i) - paso * 0.32} y={172 - alto} width={paso * 0.64} height={alto} rx="1"
            fill={p.casos > p.umbral && p.casos >= 2 ? 'var(--color-riesgo-alto)' : 'rgb(255 255 255 / 0.75)'} />
        )
      })}
      <polyline points={linea(p => 172 - (p.umbral / maxCasos) * 112)} fill="none" stroke="var(--color-riesgo-medio)" strokeWidth="1.2" strokeDasharray="3 3" />
      </g>
      <polyline points={linea(p => 172 - ((p.lluvia_mm ?? 0) / maxLluvia) * 60)} fill="none" stroke="var(--color-azul)" strokeWidth="1.8" strokeLinejoin="round" />
      <line x1="40" x2="360" y1="172" y2="172" stroke={MUY_TENUE} />
    </Lienzo>
  )
}

function Boletin() {
  return (
    <div className="absolute inset-0 grid place-items-center">
      <CaratulaBoletin className="h-[88%] rounded-[3px] shadow-[0_0_0_1px_rgb(255_255_255/0.14)] transition-transform duration-500 ease-salida group-hover:-translate-y-1.5" />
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
    { titulo: 'Pronóstico a 2, 3 y 4 semanas', texto: 'Probabilidad de brote para cada provincia, con tiempo para fumigar, abastecer y avisar.', ancha: true, maqueta: <Pronostico top={top[0]} /> },
    { titulo: 'Ranking de intervención', texto: 'Las 24 provincias ordenadas por riesgo, para decidir dónde ir primero.', maqueta: <Ranking filas={top.slice(0, 3)} /> },
    { titulo: 'Por qué ese riesgo', texto: 'Qué variables empujan cada pronóstico hacia arriba o hacia abajo.', maqueta: <PorQue /> },
    { titulo: 'Simulador «¿y si llueve?»', texto: 'Cambia la lluvia o los casos y mira cómo se mueve la probabilidad.', maqueta: <Simulador /> },
    { titulo: 'Chat con IA local', texto: 'Pregunta en español por el riesgo, los casos o las alertas. Responde con los datos, sin salir del equipo.', ancha: true, maqueta: <Chat top={top} /> },
    { titulo: 'Alertas en vivo', texto: 'Cada semana nueva entra por Kafka y las alertas llegan en segundos.', maqueta: <Alertas top={top} /> },
    { titulo: 'Boletín semanal en PDF', texto: 'Mapa, ranking y recomendaciones en un documento listo para imprimir o enviar.', maqueta: <Boletin /> },
    { titulo: 'Historial desde 2020', texto: 'Los casos y la lluvia de cada provincia, semana a semana, frente a lo normal para la época.', maqueta: <Historial detalle={datos?.detalle} /> },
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
