import { motion } from 'motion/react'
import type { ReactNode } from 'react'
import { Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { porcentaje } from '../datos/formato'
import type { RiesgoProvincia } from '../datos/tipos'
import { COLOR_NIVEL } from './mapa/MapaPuntos'

const TEXTO = '#F5F3EE'
const TENUE = 'rgb(245 243 238 / 0.28)'
const MUY_TENUE = 'rgb(245 243 238 / 0.12)'
const MONO = { fontFamily: 'var(--font-mono)', letterSpacing: '0.06em' }

/** Marcos en las cuatro esquinas, como corchetes. */
function Esquinas() {
  const c = 'pointer-events-none absolute size-2.5 border-texto-3'
  return (
    <>
      <span aria-hidden className={`${c} -left-px -top-px border-l border-t`} />
      <span aria-hidden className={`${c} -right-px -top-px border-r border-t`} />
      <span aria-hidden className={`${c} -bottom-px -left-px border-b border-l`} />
      <span aria-hidden className={`${c} -bottom-px -right-px border-b border-r`} />
    </>
  )
}

function Tarjeta({ titulo, texto, ancha = false, indice, children }: {
  titulo: string; texto: string; ancha?: boolean; indice: number; children: ReactNode
}) {
  return (
    <motion.article initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.25 }} transition={{ delay: (indice % 4) * 0.08, duration: 0.7, ease: [0.22, 1, 0.36, 1] }}
      className={`group relative flex flex-col border border-borde bg-superficie ${ancha ? 'sm:col-span-2' : ''}`}>
      <Esquinas />
      <div className="relative h-[clamp(190px,13vw,340px)] overflow-hidden border-b border-borde bg-[repeating-linear-gradient(135deg,rgb(255_255_255/0.022)_0_1px,transparent_1px_10px)]">
        {children}
      </div>
      <div className="p-6 2xl:p-8">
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
      <rect x="560" y="20" width="220" height="160" fill="rgb(245 243 238 / 0.035)" />
      <line x1="560" y1="20" x2="560" y2="180" stroke={TENUE} strokeDasharray="2 4" />
      <text x="772" y="172" textAnchor="end" fontSize="9" fill={TENUE} style={MONO}>PRONÓSTICO</text>
      {[60, 100, 140].map(y => <line key={y} x1="40" x2="780" y1={y} y2={y} stroke={MUY_TENUE} />)}
      <path d={pasado} fill="none" stroke={TEXTO} strokeWidth="1.6" />
      <path d={futuro} fill="none" stroke={top ? COLOR_NIVEL[top.nivel] : TEXTO} strokeWidth="1.6" strokeDasharray="4 4"
        className="transition-[stroke-dashoffset] duration-[1.2s] group-hover:[stroke-dashoffset:-24]" />
      <circle cx="720" cy="46" r="4.5" fill={top ? COLOR_NIVEL[top.nivel] : TEXTO} />
      <circle cx="720" cy="46" r="9" fill="none" stroke={top ? COLOR_NIVEL[top.nivel] : TEXTO} opacity=".35"
        className="animate-[late_2.6s_ease-in-out_infinite]" />
      <g transform="translate(604,18)">
        <rect width="92" height="20" rx="2" fill={TEXTO} />
        <text x="46" y="13.5" textAnchor="middle" fontSize="9.5" fill="#0B0B0B" style={MONO}>
          {top ? `${top.provincia.toUpperCase().slice(0, 7)} ${porcentaje(top.probabilidad)}` : 'PRED'}
        </text>
      </g>
    </Lienzo>
  )
}

function Ranking({ filas }: { filas: RiesgoProvincia[] }) {
  return (
    <Lienzo>
      {filas.map((r, i) => (
        <g key={r.cod_provincia} transform={`translate(40,${48 + i * 44})`}
          className="transition-transform duration-500 group-hover:translate-x-[6px]" style={{ transitionDelay: `${i * 60}ms` }}>
          <text y="4" fontSize="10" fill={TENUE} style={MONO}>{String(i + 1).padStart(2, '0')}</text>
          <text x="28" y="4" fontSize="13" fill={TEXTO} style={{ fontFamily: 'var(--font-texto)' }}>{r.provincia}</text>
          <line x1="28" x2="320" y1="16" y2="16" stroke={MUY_TENUE} strokeWidth="2" />
          <line x1="28" x2={28 + 292 * r.probabilidad} y1="16" y2="16" stroke={COLOR_NIVEL[r.nivel]} strokeWidth="2" />
          <text x="320" y="4" textAnchor="end" fontSize="11" fill={TEXTO} style={MONO}>{porcentaje(r.probabilidad)}</text>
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
            <text x={peso > 0 ? 192 : 208} y="4" textAnchor={peso > 0 ? 'end' : 'start'} fontSize="10" fill={TENUE} style={MONO}>
              {nombre.toUpperCase()}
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
      <text x="40" y="58" fontSize="10" fill={TENUE} style={MONO}>LLUVIA DE LA SEMANA</text>
      <line x1="40" x2="360" y1="84" y2="84" stroke={MUY_TENUE} strokeWidth="3" strokeLinecap="round" />
      <g className="transition-transform duration-700 ease-out group-hover:translate-x-[110px]">
        <line x1="40" x2="170" y1="84" y2="84" stroke={TEXTO} strokeWidth="3" strokeLinecap="round" />
        <circle cx="170" cy="84" r="9" fill={TEXTO} />
      </g>
      <text x="40" y="128" fontSize="10" fill={TENUE} style={MONO}>PROBABILIDAD</text>
      <text x="40" y="162" fontSize="30" fill={TEXTO} style={MONO}
        className="transition-opacity duration-300 group-hover:opacity-0">52 %</text>
      <text x="40" y="162" fontSize="30" fill="var(--color-riesgo-alto)" style={MONO}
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
      <p className="max-w-[85%] rounded-[14px] rounded-bl-[3px] border border-borde bg-superficie-2 px-4 py-2.5 text-texto-2 transition-colors duration-300 group-hover:text-texto">
        {respuesta}
        <span className="rotulo mt-2 block text-[10px] text-texto-3">Verificada con los datos · modelo local</span>
      </p>
    </div>
  )
}

function Alertas({ top }: { top: RiesgoProvincia[] }) {
  return (
    <div className="absolute inset-0 flex flex-col justify-center gap-2 px-[10%]">
      {top.slice(0, 3).map((r, i) => (
        <div key={r.cod_provincia} style={{ transitionDelay: `${i * 70}ms` }}
          className="rotulo flex items-center gap-3 border-b border-borde pb-2 text-[10.5px] text-texto-2 transition-transform duration-500 group-hover:translate-y-[-4px] 2xl:text-[12px]">
          <span className={`size-1.5 rounded-full ${i === 0 ? 'animate-[late_1.6s_ease-in-out_infinite]' : ''}`} style={{ background: COLOR_NIVEL[r.nivel] }} />
          <span className="text-texto">{r.provincia}</span>
          <span className="ml-auto">Dengue · {porcentaje(r.probabilidad)}</span>
        </div>
      ))}
      <p className="rotulo mt-1 text-[10px] text-texto-3">Kafka → Spark → WebSocket</p>
    </div>
  )
}

function Boletin() {
  return (
    <Lienzo>
      <g className="transition-transform duration-500 group-hover:-translate-y-1.5">
        <rect x="140" y="22" width="120" height="160" rx="2" fill="#1C1C1A" stroke={TENUE} />
        <rect x="152" y="34" width="56" height="6" fill={TEXTO} />
        <rect x="152" y="46" width="84" height="3" fill={TENUE} />
        {Array.from({ length: 42 }, (_, i) => (
          <circle key={i} cx={160 + (i % 7) * 12} cy={66 + Math.floor(i / 7) * 10} r="2.6"
            fill={[10, 11, 17, 18, 24].includes(i) ? 'var(--color-riesgo-alto)' : [3, 4, 9, 16, 23, 25, 31].includes(i) ? 'var(--color-riesgo-medio)' : 'var(--color-riesgo-bajo)'} />
        ))}
        {[136, 146, 156, 166].map(y => <rect key={y} x="152" y={y} width={y === 166 ? 60 : 96} height="3" fill={MUY_TENUE} />)}
      </g>
      <g transform="translate(236,150)">
        <rect width="40" height="18" rx="2" fill={TEXTO} />
        <text x="20" y="12.5" textAnchor="middle" fontSize="9" fill="#0B0B0B" style={MONO}>PDF</text>
      </g>
    </Lienzo>
  )
}

export function Telegram({ top }: { top?: RiesgoProvincia }) {
  return (
    <div className="absolute inset-0 flex flex-col justify-center gap-3 px-[8%] text-[13px] 2xl:text-[15.5px]">
      <p className="rotulo self-end rounded-full border border-borde px-3 py-1.5 text-[11px] text-texto-2">/suscribir</p>
      <div className="max-w-[88%] rounded-[14px] rounded-bl-[3px] border border-borde bg-superficie-2 px-4 py-3 transition-transform duration-500 group-hover:-translate-y-1">
        <p className="rotulo flex items-center gap-2 text-[10px] text-texto-3">
          <span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[top?.nivel ?? 'alto'] }} /> KADI · Alerta
        </p>
        <p className="mt-1.5 text-texto-2">
          {top ? <>Riesgo <span className="text-texto">{top.nivel}</span> de dengue en <span className="text-texto">{top.provincia}</span>: {porcentaje(top.probabilidad)}.</>
            : 'Alerta de riesgo alto.'}
        </p>
      </div>
    </div>
  )
}

/** Las ocho capacidades del sistema, cada una con una maqueta pequeña que se mueve al pasar el mouse. */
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
    { titulo: 'Boletín semanal en PDF', texto: 'Mapa, ranking y recomendaciones en un documento listo para imprimir o enviar.', ancha: true, maqueta: <Boletin /> },
    { titulo: 'Avisos por Telegram', texto: 'Suscríbete al bot y recibe en el teléfono las alertas de tu provincia.', ancha: true, maqueta: <Telegram top={top[0]} /> },
  ]
  return (
    <Seccion id="que-hace" rotulo="01 · Qué hace">
      <div className="mt-8 flex flex-wrap items-end justify-between gap-6">
        <h2 className="titular max-w-[13em] text-[clamp(36px,3.6vw,120px)]">Todo lo que necesita una brigada para llegar antes</h2>
        <p className="max-w-[28em] text-[clamp(15px,0.95vw,22px)] text-texto-2">
          KADI convierte las gacetas del Ministerio de Salud, el clima y el radar satelital en decisiones para la semana que viene.
        </p>
      </div>
      <div className="mt-16 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4 2xl:gap-5">
        {tarjetas.map((t, i) => (
          <Tarjeta key={t.titulo} titulo={t.titulo} texto={t.texto} ancha={t.ancha} indice={i}>{t.maqueta}</Tarjeta>
        ))}
      </div>
    </Seccion>
  )
}
