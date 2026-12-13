import { type PointerEvent, useState } from 'react'
import { marcasAlineadas } from '../datos/ejes'
import { numero } from '../datos/formato'
import type { DetalleProvincia } from '../datos/tipos'

const ANCHO = 720
const ALTO = 300
const IZQ = 50
const DER = ANCHO - 6
const PISO = 270
const TECHO = 12
const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

/** "2025-12-07" → Date local, sin desfase por zona horaria. */
const dia = (iso: string) => new Date(`${iso}T00:00:00`)
const fechaLarga = (d: Date) => d.toLocaleDateString('es-EC', { day: 'numeric', month: 'long', year: 'numeric' })

/**
 * Contenido de la ventana «¿Qué es un brote?»: la regla y, como ejemplo, el último año de dengue de la provincia con
 * más riesgo, con los casos y el umbral tal como los da la API. La línea se pone roja cuando los casos pasan el umbral.
 */
export function QueEsUnBrote({ detalle }: { detalle: DetalleProvincia }) {
  const serie = detalle.serie.slice(-52)
  const [indice, setIndice] = useState<number | null>(null)
  if (serie.length < 2) return null

  const max = Math.max(...serie.map(p => Math.max(p.casos, p.umbral)))
  const marcasY = marcasAlineadas(max, 4)
  const tope = marcasY.at(-1) ?? max
  const x = (i: number) => IZQ + (i / (serie.length - 1)) * (DER - IZQ)
  const y = (v: number) => PISO - (v / tope) * (PISO - TECHO)
  const casos = serie.map((p, i) => `${x(i)},${y(p.casos)}`)
  const umbral = serie.map((p, i) => `${x(i)},${y(p.umbral)}`)
  const enBrote = (i: number) => serie[i].casos > serie[i].umbral && serie[i].casos >= 2
  const rojos = serie.slice(1).map((_, i) => i).filter(i => enBrote(i) && enBrote(i + 1))

  // Rótulos del eje x: el primer lunes de enero, abril, julio y octubre
  const meses = serie.flatMap((p, i) => {
    const d = dia(p.inicio)
    const antes = i > 0 ? dia(serie[i - 1].inicio).getMonth() : -1
    return d.getMonth() !== antes && d.getMonth() % 3 === 0 && i > 0 && i < serie.length - 2
      ? [{ i, texto: d.getMonth() === 0 ? String(d.getFullYear()) : MESES[d.getMonth()] }] : []
  })

  // Lo que se cuenta al lado, sacado de la misma serie
  const semanasEnBrote = serie.filter((_, i) => enBrote(i)).length
  const primera = serie.findIndex((_, i) => enBrote(i))
  const ultima = serie.at(-1)!
  const fin = dia(ultima.inicio)
  fin.setDate(fin.getDate() + 6)
  const umbrales = serie.map(p => p.umbral)
  const veces = ultima.umbral > 0 ? ultima.casos / ultima.umbral : null

  const foco = indice ?? serie.length - 1
  const p = serie[foco]
  const mover = (e: PointerEvent<SVGSVGElement>) => {
    const r = e.currentTarget.getBoundingClientRect()
    const vx = ((e.clientX - r.left) / r.width) * (ANCHO + 8) - 4
    setIndice(Math.max(0, Math.min(serie.length - 1, Math.round(((vx - IZQ) / (DER - IZQ)) * (serie.length - 1)))))
  }

  return (
    <div className="mt-6 grid grid-cols-1 items-start gap-x-[clamp(32px,4vw,90px)] gap-y-8 lg:grid-cols-[1fr_1.25fr]">
      <div className="max-w-[38em] space-y-3 text-[15px] leading-relaxed text-texto-2 2xl:text-[17px]">
        <p>Hay brote cuando los casos de la semana superan el umbral de la provincia: lo normal para esa época entre 2020 y 2024, más dos desviaciones estándar. Además tiene que haber al menos 2 casos.</p>
        <p>Avisamos desde el 15 % de probabilidad para que se escapen pocos: una alerta de más cuesta una visita; un brote sin aviso cuesta semanas de contagios.</p>
        <h3 className="pt-3 text-[15px] font-medium text-texto 2xl:text-[17px]">Cómo leer el gráfico</h3>
        <p>
          Son los casos de dengue que el MSP notificó cada semana en {detalle.provincia}, del {fechaLarga(dia(serie[0].inicio))} al {fechaLarga(fin)}.
          {' '}La línea punteada es el umbral de cada semana. No es fija, porque cada época del año tiene su normal: aquí va
          de <span className="cifra text-texto">{numero(Math.min(...umbrales))}</span> a <span className="cifra text-texto">{numero(Math.max(...umbrales))}</span> casos por semana.
        </p>
        <p>
          {semanasEnBrote > 0
            ? <>La línea se pone roja cuando los casos pasan el umbral: <span className="cifra text-texto">{semanasEnBrote}</span> de estas 52 semanas, la primera, la del {fechaLarga(dia(serie[primera].inicio))}.</>
            : <>En estas 52 semanas los casos no pasaron el umbral, así que no hubo brote.</>}
          {veces != null && veces > 1 && enBrote(serie.length - 1) && <> En la última semana hubo <span className="cifra text-texto">{numero(ultima.casos)}</span> casos, {numero(veces, 1)} veces el umbral.</>}
        </p>
      </div>
      <figure>
        <figcaption className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2 text-[14px] text-texto-2 2xl:text-[16px]">
          <span className="text-texto">Dengue en {detalle.provincia}, último año</span>
          <span className="flex flex-wrap gap-x-5 gap-y-1">
            <span className="flex items-center gap-2"><span className="h-[2px] w-5 bg-texto" />Casos</span>
            <span className="flex items-center gap-2"><span className="h-[2px] w-5 bg-riesgo-alto" />En brote</span>
            <span className="flex items-center gap-2"><span className="w-5 border-t-2 border-dashed border-white/40" />Umbral</span>
          </span>
        </figcaption>
        <svg viewBox={`-4 0 ${ANCHO + 8} ${ALTO}`} className="mt-4 w-full touch-none" role="img" onPointerMove={mover} onPointerLeave={() => setIndice(null)}
          aria-label={`Casos semanales de dengue en ${detalle.provincia} frente a su umbral de brote`}>
          {marcasY.map(m => (
            <g key={m}>
              <line x1={IZQ} x2={DER} y1={y(m)} y2={y(m)} stroke={`rgb(255 255 255 / ${m === 0 ? 0.12 : 0.05})`} />
              <text x={IZQ - 10} y={y(m)} dy="0.32em" textAnchor="end" className="cifra" fontSize="14" fill="rgb(255 255 255 / 0.45)">{numero(m)}</text>
            </g>
          ))}
          {meses.map(m => (
            <text key={m.i} x={x(m.i)} y={PISO + 22} textAnchor="middle" className="cifra" fontSize="14" fill="rgb(255 255 255 / 0.45)">{m.texto}</text>
          ))}
          <path d={`M${umbral.join('L')}L${DER},${PISO}L${IZQ},${PISO}Z`} fill="rgb(255 255 255 / 0.045)" />
          <polyline points={umbral.join(' ')} fill="none" stroke="rgb(255 255 255 / 0.4)" strokeWidth="1.5" strokeDasharray="4 5" />
          <polyline points={casos.join(' ')} fill="none" stroke="#FFFFFF" strokeWidth="2" strokeLinejoin="round" />
          {rojos.map(i => (
            <path key={i} d={`M${casos[i]}L${casos[i + 1]}`} fill="none" stroke="var(--color-riesgo-alto)" strokeWidth="2.6" strokeLinecap="round" />
          ))}
          {indice != null && <line x1={x(foco)} x2={x(foco)} y1={TECHO} y2={PISO} stroke="rgb(255 255 255 / 0.18)" />}
          <circle cx={x(foco)} cy={y(p.umbral)} r="3.5" fill="#000" stroke="rgb(255 255 255 / 0.6)" strokeWidth="1.5" />
          <circle cx={x(foco)} cy={y(p.casos)} r="4.5" fill={enBrote(foco) ? 'var(--color-riesgo-alto)' : '#fff'} />
        </svg>
        <p className="mt-3 text-[14px] text-texto-2 2xl:text-[16px]" aria-live="polite">
          Semana del {fechaLarga(dia(p.inicio))}: <span className="cifra text-texto">{numero(p.casos)}</span> casos, umbral <span className="cifra text-texto">{numero(p.umbral)}</span>
          {enBrote(foco) ? <span className="text-riesgo-alto"> · en brote</span> : <span> · sin brote</span>}
          {indice == null && <span className="text-texto-3"> · pase el cursor por el gráfico para ver otra semana</span>}
        </p>
      </figure>
    </div>
  )
}
