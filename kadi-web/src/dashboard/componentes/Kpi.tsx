import type { ReactNode } from 'react'
import { useTablero } from '../estado'
import type { IdSeccion } from '../secciones'
import { Icono, ICONOS } from './Icono'
import { Esqueleto } from './Tarjeta'

interface Props {
  titulo: string
  valor: ReactNode
  /** Unidad o complemento al lado de la cifra */
  unidad?: ReactNode
  /** Línea de abajo: comparación o contexto */
  pie?: ReactNode
  grafico?: ReactNode
  /** Sección a la que lleva la flecha */
  destino: IdSeccion
  textoDestino: string
  cargando?: boolean
}

/** Indicador con cifra grande, mini-gráfico y una flecha que lleva a la sección donde se ve en detalle. */
export function Kpi({ titulo, valor, unidad, pie, grafico, destino, textoDestino, cargando }: Props) {
  const { ir } = useTablero()
  return (
    <section className="tarjeta group flex h-full min-h-[9.5rem] flex-col justify-between gap-4 p-5">
      <header className="flex items-start justify-between gap-3">
        <h3 className="text-[0.82rem] text-tinta-2">{titulo}</h3>
        <button type="button" onClick={() => ir(destino)} aria-label={textoDestino} title={textoDestino}
          className="grid size-8 shrink-0 place-items-center rounded-full border border-white/[0.1] bg-white/[0.04] text-tinta-2 transition-all duration-300 hover:border-white/25 hover:bg-tinta hover:text-negro group-hover:text-tinta group-hover:hover:text-negro">
          <Icono d={ICONOS.flecha} className="size-[0.85rem] transition-transform duration-300 group-hover:rotate-45" grosor={1.6} />
        </button>
      </header>
      <div className="flex items-end justify-between gap-4">
        <div className="min-w-0">
          {cargando ? <Esqueleto className="h-9 w-24" /> : (
            <p className="flex items-baseline gap-2">
              <span className="text-[2.35rem] font-medium leading-none tracking-[-0.04em] text-tinta">{valor}</span>
              {unidad && <span className="text-[0.82rem] text-tinta-3">{unidad}</span>}
            </p>
          )}
          {pie && <div className="mt-2.5 min-h-[2.3em] text-[0.74rem] leading-[1.15rem] text-tinta-3">{pie}</div>}
        </div>
        {!cargando && grafico && <div className="shrink-0">{grafico}</div>}
      </div>
    </section>
  )
}

/** Chip de variación: ↑ rojo si sube (más casos es peor), ↓ verde si baja. */
export function Variacion({ actual, anterior, sufijo = 'en una semana' }: { actual: number; anterior: number; sufijo?: string }) {
  if (!anterior) return null
  const cambio = (actual - anterior) / anterior
  const sube = cambio > 0
  return (
    <span className="flex flex-wrap items-center gap-1.5">
      <span className={`mono inline-flex items-center gap-0.5 rounded-full px-1.5 py-px text-[0.7rem] ${sube ? 'bg-rojo/12 text-rojo' : 'bg-verde/12 text-verde'}`}>
        {sube ? '↑' : '↓'} {Math.abs(cambio * 100).toFixed(1).replace('.', ',')} %
      </span>
      {sufijo}
    </span>
  )
}
