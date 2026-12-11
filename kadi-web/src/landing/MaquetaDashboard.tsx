import { useId } from 'react'
import { LogoPlano } from '../componentes/marca/Logo'
import { idSvg } from '../componentes/marca/trazos'
import { numero, porcentaje } from '../datos/formato'
import { resumenSemana } from '../datos/resumen'
import type { DatosLanding, Nivel, PuntoSerie } from '../datos/tipos'
import { COLOR_NIVEL } from './mapa/MapaPuntos'

// Maqueta del dashboard para el hero: la vista de detalle de la provincia con más riesgo, con datos reales.
// Todo se mide en em sobre una base de 1 % del ancho (font-size: 1cqw), así escala entera con su contenedor.

const SEMANAS = 26

function Icono({ d, activo = false }: { d: string; activo?: boolean }) {
  return (
    <span className={`grid size-[2.6em] place-items-center rounded-full ${activo ? 'bg-white/[0.09] text-texto' : 'text-texto-3'}`}>
      <svg viewBox="0 0 16 16" className="w-[1.15em]" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round">
        <path d={d} />
      </svg>
    </span>
  )
}

function Tarjeta({ titulo, valor, unidad, nota, destacada = false, serie }: {
  titulo: string; valor: string; unidad?: string; nota: string; destacada?: boolean; serie: number[]
}) {
  const max = Math.max(...serie, 1)
  const puntos = serie.map((v, i) => `${(i / (serie.length - 1)) * 100},${28 - (v / max) * 26}`).join(' ')
  return (
    <div className={`relative overflow-hidden rounded-[0.9em] border p-[1.2em] ${destacada ? 'border-white/15 bg-[#1B1B19]' : 'border-white/[0.07] bg-[#131312]'}`}>
      {destacada && <span className="absolute inset-x-0 top-0 h-[2px] bg-[var(--color-riesgo-alto)]" />}
      <p className="text-[0.92em] text-texto-3">{titulo}</p>
      <p className="mt-[0.5em] font-cifra text-[1.9em] leading-none tracking-[-0.02em] text-texto tabular-nums">
        {valor}{unidad && <span className="ml-[0.2em] font-mono text-[0.5em] text-texto-2">{unidad}</span>}
      </p>
      <div className="mt-[0.9em] flex items-end justify-between gap-[0.6em]">
        <p className="text-[0.82em] text-texto-3">{nota}</p>
        <svg viewBox="0 0 100 30" className="h-[1.9em] w-[38%] shrink-0" preserveAspectRatio="none" aria-hidden>
          <polyline points={puntos} fill="none" stroke={destacada ? 'var(--color-riesgo-alto)' : 'rgb(245 243 238 / 0.55)'} strokeWidth="1.6" vectorEffect="non-scaling-stroke" />
        </svg>
      </div>
    </div>
  )
}

function Grafico({ serie }: { serie: PuntoSerie[] }) {
  const id = idSvg(useId())
  const ancho = 640
  const alto = 230
  const maxCasos = Math.max(...serie.map(p => Math.max(p.casos, p.umbral)), 1) * 1.12
  const maxLluvia = Math.max(...serie.map(p => p.lluvia_mm ?? 0), 1) * 1.15
  const paso = ancho / serie.length
  const barra = paso * 0.56
  const y = (v: number) => alto - (v / maxCasos) * alto
  const lluvia = serie.map((p, i) => `${i * paso + paso / 2},${alto - ((p.lluvia_mm ?? 0) / maxLluvia) * alto * 0.62}`).join(' ')
  const ultimo = serie.length - 1
  const actual = serie[ultimo]
  return (
    <div className="relative">
      <svg viewBox={`0 0 ${ancho} ${alto + 24}`} className="w-full" aria-hidden>
        <defs>
          <pattern id={`${id}-raya`} width="6" height="6" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
            <line x1="0" y1="0" x2="0" y2="6" stroke="rgb(245 243 238 / 0.28)" strokeWidth="2" />
          </pattern>
        </defs>
        {[0.25, 0.5, 0.75].map(f => <line key={f} x1="0" x2={ancho} y1={alto * f} y2={alto * f} stroke="rgb(245 243 238 / 0.06)" strokeDasharray="3 5" />)}
        {serie.map((p, i) => {
          const alta = Math.max(alto - y(p.casos), 3)
          const esActual = i === ultimo
          return (
            <rect key={p.inicio} x={i * paso + (paso - barra) / 2} y={alto - alta} width={barra} height={alta} rx={barra / 2}
              fill={esActual ? '#F5F3EE' : `url(#${id}-raya)`} stroke={esActual ? 'none' : 'rgb(245 243 238 / 0.22)'} />
          )
        })}
        {/* Canal endémico (umbral de brote) */}
        <line x1="0" x2={ancho} y1={y(actual.umbral)} y2={y(actual.umbral)} stroke="var(--color-riesgo-alto)" strokeOpacity=".7" strokeDasharray="5 5" />
        <polyline points={lluvia} fill="none" stroke="rgb(245 243 238 / 0.6)" strokeWidth="1.5" strokeLinejoin="round" />
        {serie.map((p, i) => i % 5 === ultimo % 5 && (
          <text key={p.inicio} x={i * paso + paso / 2} y={alto + 18} textAnchor="middle" fontSize="10.5" fill="rgb(245 243 238 / 0.38)"
            style={{ fontFamily: 'var(--font-mono)' }}>SE{p.semana}</text>
        ))}
      </svg>
      <div className="absolute right-[1%] top-[2%] rounded-[0.6em] border border-white/10 bg-[#0B0B0B] px-[0.9em] py-[0.7em] text-[0.82em] shadow-[0_12px_30px_-10px_rgb(0_0_0/0.9)]">
        <p className="text-texto">Semana {actual.semana} · {actual.anio}</p>
        <p className="mt-[0.35em] flex justify-between gap-[1.6em] text-texto-3">Casos <span className="text-texto tabular-nums">{numero(actual.casos)}</span></p>
        <p className="flex justify-between gap-[1.6em] text-texto-3">Lluvia <span className="text-texto tabular-nums">{numero(actual.lluvia_mm ?? 0, 1)} mm</span></p>
      </div>
      <p className="absolute left-[1%] text-[0.78em] text-[var(--color-riesgo-alto)]" style={{ top: `${(y(actual.umbral) / (alto + 24)) * 100 - 9}%` }}>
        Umbral de brote
      </p>
    </div>
  )
}

function Medidor({ probabilidad, nivel }: { probabilidad: number; nivel: Nivel }) {
  const radio = 80
  const largo = Math.PI * radio
  const marcas = Array.from({ length: 31 }, (_, i) => {
    const a = Math.PI - (i / 30) * Math.PI
    const r1 = radio + 12
    const r2 = radio + (i % 5 === 0 ? 22 : 17)
    return { x1: 100 + r1 * Math.cos(a), y1: 100 - r1 * Math.sin(a), x2: 100 + r2 * Math.cos(a), y2: 100 - r2 * Math.sin(a), lleno: i / 30 <= probabilidad }
  })
  return (
    <svg viewBox="-6 -10 212 118" className="w-full" aria-hidden>
      {marcas.map((m, i) => (
        <line key={i} x1={m.x1} y1={m.y1} x2={m.x2} y2={m.y2} stroke={m.lleno ? '#F5F3EE' : 'rgb(245 243 238 / 0.18)'} strokeWidth="1.6" strokeLinecap="round" />
      ))}
      <path d={`M${100 - radio},100 A${radio},${radio} 0 0 1 ${100 + radio},100`} fill="none" stroke="rgb(245 243 238 / 0.08)" strokeWidth="12" strokeLinecap="round" />
      <path d={`M${100 - radio},100 A${radio},${radio} 0 0 1 ${100 + radio},100`} fill="none" stroke={COLOR_NIVEL[nivel]} strokeWidth="12" strokeLinecap="round"
        strokeDasharray={`${largo * probabilidad} ${largo}`} />
    </svg>
  )
}

/** La ventana del dashboard con los datos de la semana; sin datos todavía, solo el marco. */
export function MaquetaDashboard({ datos }: { datos: DatosLanding | null }) {
  const top = datos?.riesgo.dengue[0]
  const serie = datos?.detalle.serie.slice(-SEMANAS) ?? []
  const anterior = serie.at(-2)
  const rango = datos ? resumenSemana(datos.riesgo.dengue).rango : ''
  const p3 = datos?.detalle.probabilidades.find(p => p.horizonte === top?.horizonte)?.probabilidad ?? top?.probabilidad ?? 0
  const variacion = top && anterior ? Math.round(((top.casos - anterior.casos) / Math.max(anterior.casos, 1)) * 100) : 0

  return (
    <div className="[container-type:inline-size]">
      <div className="overflow-hidden rounded-[1.4cqw] border border-white/[0.1] bg-[#0E0E0D] shadow-[0_60px_120px_-30px_rgb(0_0_0/0.95),inset_0_1px_0_rgb(255_255_255/0.08)]"
        style={{ fontSize: '1cqw' }}>
        {/* Barra superior */}
        <div className="flex items-center justify-between border-b border-white/[0.07] px-[1.6em] py-[1em]">
          <LogoPlano className="h-[1.05em] text-texto" />
          <div className="flex gap-[0.3em] rounded-full border border-white/[0.07] p-[0.3em] text-[0.88em]">
            {['Riesgo', 'Provincia', 'Chat', 'Alertas'].map(t => (
              <span key={t} className={`rounded-full px-[1em] py-[0.35em] ${t === 'Provincia' ? 'bg-texto text-fondo' : 'text-texto-3'}`}>{t}</span>
            ))}
          </div>
          <span className="flex items-center gap-[0.5em] rounded-full border border-white/[0.07] px-[0.9em] py-[0.35em] text-[0.82em] text-texto-2">
            <span className="size-[0.5em] rounded-full bg-[var(--color-riesgo-bajo)]" /> En vivo
          </span>
        </div>

        <div className="flex gap-[1.4em] p-[1.6em]">
          {/* Barra lateral de íconos */}
          <div className="flex h-fit flex-col gap-[0.4em] rounded-full border border-white/[0.07] bg-[#131312] p-[0.35em]">
            <Icono d="M2 3h12M2 8h12M2 13h7" />
            <Icono d="M3 13V8m5 5V3m5 10V6" activo />
            <Icono d="M3 4h10v7H7l-3 2.5V11H3z" />
            <Icono d="M8 2.5a4 4 0 0 0-4 4V10l-1.5 2h11L12 10V6.5a4 4 0 0 0-4-4zM6.5 13.5a1.5 1.5 0 0 0 3 0" />
            <Icono d="M8 5.5v3l2 1.2M14 8A6 6 0 1 1 2 8a6 6 0 0 1 12 0z" />
          </div>

          <div className="min-w-0 flex-1">
            <div className="flex items-end justify-between">
              <div>
                <p className="text-[0.92em] text-texto-3">Dengue · semana {rango}</p>
                <p className="titular mt-[0.2em] text-[2.6em]">{top?.provincia ?? ' '}</p>
              </div>
              <div className="flex gap-[0.3em] rounded-full border border-white/[0.07] p-[0.3em] text-[0.86em]">
                <span className="rounded-full bg-white/[0.09] px-[1em] py-[0.35em] text-texto">Dengue</span>
                <span className="px-[1em] py-[0.35em] text-texto-3">Leptospirosis</span>
              </div>
            </div>

            {top && (
              <>
                <div className="mt-[1.4em] grid grid-cols-4 gap-[0.9em]">
                  <Tarjeta destacada titulo="Casos esta semana" valor={numero(top.casos)} nota={`${variacion >= 0 ? '+' : ''}${variacion} % vs. semana anterior`} serie={serie.map(p => p.casos)} />
                  <Tarjeta titulo="Tasa por 100 000 hab." valor={numero(top.tasa100k, 1)} nota={`Umbral: ${numero(top.umbral)} casos`} serie={serie.map(p => p.casos)} />
                  <Tarjeta titulo="Lluvia" valor={numero(top.lluvia_mm ?? 0, 1)} unidad="mm" nota="Promedio de la semana" serie={serie.map(p => p.lluvia_mm ?? 0)} />
                  <Tarjeta titulo="Agua estancada" valor={numero(top.agua_estancada_pct ?? 0, 1)} unidad="%" nota="Radar Sentinel-1" serie={serie.map(p => p.agua_estancada_pct ?? 0)} />
                </div>

                <div className="mt-[0.9em] grid grid-cols-[1fr_1.75fr] gap-[0.9em]">
                  <div className="flex flex-col rounded-[0.9em] border border-white/[0.07] bg-[#131312] p-[1.3em]">
                    <p className="text-[1.05em] text-texto">Probabilidad de brote</p>
                    <div className="relative mt-[0.8em]">
                      <Medidor probabilidad={p3} nivel={top.nivel} />
                      <p className="absolute inset-x-0 bottom-[2%] text-center">
                        <span className="font-mono text-[2.4em] leading-none text-texto">{porcentaje(p3)}</span>
                        <span className="block text-[0.8em] text-texto-3">a {top.horizonte} semanas</span>
                      </p>
                    </div>
                    <div className="mt-auto grid grid-cols-3 gap-[0.4em] pt-[1em]">
                      {datos?.detalle.probabilidades.map(p => (
                        <div key={p.horizonte} className="rounded-[0.6em] border border-white/[0.07] px-[0.6em] py-[0.5em] text-center">
                          <p className="text-[0.75em] text-texto-3">{p.horizonte} semanas</p>
                          <p className="font-mono text-[1.05em] text-texto">{p.probabilidad === null ? '—' : porcentaje(p.probabilidad)}</p>
                        </div>
                      ))}
                    </div>
                  </div>
                  <div className="rounded-[0.9em] border border-white/[0.07] bg-[#131312] p-[1.3em]">
                    <div className="mb-[1em] flex items-center justify-between">
                      <p className="text-[1.05em] text-texto">Casos frente a lluvia</p>
                      <p className="flex items-center gap-[1.2em] text-[0.8em] text-texto-3">
                        <span className="flex items-center gap-[0.4em]"><span className="h-[0.9em] w-[0.5em] rounded-full bg-texto" /> Casos</span>
                        <span className="flex items-center gap-[0.4em]"><span className="h-px w-[1.2em] bg-texto-2" /> Lluvia</span>
                      </p>
                    </div>
                    <Grafico serie={serie} />
                  </div>
                </div>
              </>
            )}
            {!top && <div className="aspect-[16/7]" />}
          </div>
        </div>
      </div>
    </div>
  )
}
