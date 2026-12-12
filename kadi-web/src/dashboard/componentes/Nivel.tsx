import type { Nivel } from '../datos/tipos'
import { COLOR_NIVEL, NIVELES, NOMBRE_NIVEL } from '../graficos/util'

/** Nivel de riesgo pintado con su color. */
export function ChipNivel({ nivel }: { nivel: Nivel }) {
  return <ChipColor color={COLOR_NIVEL[nivel]}>{NOMBRE_NIVEL[nivel]}</ChipColor>
}

/** Etiqueta con el texto de un color y su fondo tenue. */
export function ChipColor({ color, children }: { color: string; children: string }) {
  return (
    <span className="inline-flex shrink-0 items-center rounded-full px-2.5 py-0.5 text-[0.74rem]" style={{ color, background: `${color}1f` }}>
      {children}
    </span>
  )
}

/** Filtro por nivel: los mismos colores que la etiqueta; el elegido se llena y los demás se apagan. */
export function FiltroNivel({ valor, alCambiar, todos = 'Todos', className = '' }: {
  valor: Nivel | null
  alCambiar: (n: Nivel | null) => void
  todos?: string
  className?: string
}) {
  const base = 'rounded-full px-3 py-1 text-[0.74rem] transition-[opacity,background-color,color] duration-200'
  return (
    <div className={`flex flex-wrap gap-1.5 ${className}`} role="group" aria-label="Filtrar por nivel">
      <button type="button" onClick={() => alCambiar(null)} aria-pressed={!valor}
        className={`${base} ${valor ? 'bg-white/[0.05] text-tinta-3 hover:text-tinta' : 'bg-white/[0.14] text-tinta'}`}>{todos}</button>
      {NIVELES.map(n => {
        const activo = valor === n
        return (
          <button key={n} type="button" onClick={() => alCambiar(activo ? null : n)} aria-pressed={activo}
            className={`${base} ${activo ? 'font-medium' : valor ? 'opacity-45 hover:opacity-100' : 'hover:brightness-125'}`}
            style={activo ? { color: '#000', background: COLOR_NIVEL[n] } : { color: COLOR_NIVEL[n], background: `${COLOR_NIVEL[n]}1f` }}>
            {NOMBRE_NIVEL[n]}
          </button>
        )
      })}
    </div>
  )
}
