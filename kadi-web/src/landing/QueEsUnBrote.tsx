import type { DetalleProvincia } from '../datos/tipos'

const ANCHO = 720
const ALTO = 300
const PISO = 270
const TECHO = 44

/** Qué cuenta como brote, con el último año de dengue de la provincia con más riesgo: la línea se pone roja cuando
 *  los casos pasan el umbral. */
export function QueEsUnBrote({ detalle }: { detalle: DetalleProvincia }) {
  const serie = detalle.serie.slice(-52)
  if (serie.length < 2) return null
  const max = Math.max(...serie.map(p => Math.max(p.casos, p.umbral)))
  const x = (i: number) => (i / (serie.length - 1)) * ANCHO
  const y = (v: number) => PISO - (v / max) * (PISO - TECHO)
  const casos = serie.map((p, i) => `${x(i)},${y(p.casos)}`)
  const umbral = serie.map((p, i) => `${x(i)},${y(p.umbral)}`)
  const enBrote = (i: number) => serie[i].casos > serie[i].umbral && serie[i].casos >= 2
  const rojos = serie.slice(1).map((_, i) => i).filter(i => enBrote(i) && enBrote(i + 1))

  return (
    <div className="tarjeta mt-5 grid grid-cols-1 items-center gap-x-[clamp(32px,5vw,110px)] gap-y-8 p-7 lg:grid-cols-[1fr_1.25fr] 2xl:mt-6 2xl:p-10">
      <div>
        <h3 className="titular text-[clamp(26px,2vw,54px)] leading-[1.08]">Qué cuenta como brote</h3>
        <div className="mt-4 max-w-[38em] space-y-3 text-[15px] leading-relaxed text-texto-2 2xl:text-[17px]">
          <p>Hay brote cuando los casos de la semana superan el umbral de la provincia: lo normal para esa época entre 2020 y 2024, más dos desviaciones estándar. Además tiene que haber al menos 2 casos.</p>
          <p>Avisamos desde el 15 % de probabilidad para que se escapen pocos: una alerta de más cuesta una visita; un brote sin aviso cuesta semanas de contagios.</p>
        </div>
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
        <svg viewBox={`-4 ${TECHO - 24} ${ANCHO + 8} ${ALTO - TECHO}`} className="mt-4 w-full" role="img"
          aria-label={`Casos semanales de dengue en ${detalle.provincia} frente a su umbral de brote`}>
          <path d={`M${umbral.join('L')}L${ANCHO},${PISO}L0,${PISO}Z`} fill="rgb(255 255 255 / 0.045)" />
          <polyline points={umbral.join(' ')} fill="none" stroke="rgb(255 255 255 / 0.4)" strokeWidth="1.5" strokeDasharray="4 5" />
          <polyline points={casos.join(' ')} fill="none" stroke="#FFFFFF" strokeWidth="2" strokeLinejoin="round" />
          {rojos.map(i => (
            <path key={i} d={`M${casos[i]}L${casos[i + 1]}`} fill="none" stroke="var(--color-riesgo-alto)" strokeWidth="2.6" strokeLinecap="round" />
          ))}
          <line x1="0" x2={ANCHO} y1={PISO} y2={PISO} stroke="rgb(255 255 255 / 0.12)" />
        </svg>
      </figure>
    </div>
  )
}
