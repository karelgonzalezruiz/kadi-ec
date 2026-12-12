import { Fragment, type ReactNode } from 'react'

export interface Mencion { nombre: string; cod: string }

const escapar = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

/** Provincias que aparecen en un texto (por nombre exacto, sin distinguir mayúsculas). */
export function provinciasEn(texto: string, provincias: Mencion[]): Mencion[] {
  const t = texto.toLocaleLowerCase('es')
  return provincias.filter(p => t.includes(p.nombre.toLocaleLowerCase('es')))
}

/** Negritas (**así**) y nombres de provincia convertidos en botones que llevan a su ficha. */
function enLinea(texto: string, provincias: Mencion[], alElegir: (cod: string) => void): ReactNode[] {
  const nombres = [...provincias].sort((a, b) => b.nombre.length - a.nombre.length).map(p => escapar(p.nombre))
  const patron = new RegExp(`(\\*\\*[^*]+\\*\\*${nombres.length ? `|${nombres.join('|')}` : ''})`, 'gi')
  return texto.split(patron).map((trozo, i) => {
    if (!trozo) return null
    if (trozo.startsWith('**') && trozo.endsWith('**')) {
      return <strong key={i} className="font-medium text-tinta">{enLinea(trozo.slice(2, -2), provincias, alElegir)}</strong>
    }
    const p = provincias.find(x => x.nombre.toLocaleLowerCase('es') === trozo.toLocaleLowerCase('es'))
    if (p) {
      return (
        <button key={i} type="button" onClick={() => alElegir(p.cod)} title={`Ver la ficha de ${p.nombre}`}
          className="rounded-[0.3rem] text-tinta underline decoration-white/30 underline-offset-[3px] transition-colors hover:decoration-white">
          {trozo}
        </button>
      )
    }
    return <Fragment key={i}>{trozo}</Fragment>
  })
}

/** Texto del chat: párrafos, listas con viñeta o número, negritas y provincias enlazadas. */
export function TextoRico({ texto, provincias, alElegir }: { texto: string; provincias: Mencion[]; alElegir: (cod: string) => void }) {
  const bloques = texto.trim().split(/\n{2,}/)
  return (
    <div className="flex flex-col gap-2.5">
      {bloques.map((bloque, i) => {
        const lineas = bloque.split('\n').map(l => l.trim()).filter(Boolean)
        const esLista = lineas.length > 0 && lineas.every(l => /^([-*•]|\d+[.)])\s+/.test(l))
        if (esLista) {
          return (
            <ul key={i} className="flex flex-col gap-1.5">
              {lineas.map((l, j) => (
                <li key={j} className="flex gap-2.5">
                  <span className="mt-[0.6em] size-1 shrink-0 rounded-full bg-tinta-3" />
                  <span>{enLinea(l.replace(/^([-*•]|\d+[.)])\s+/, ''), provincias, alElegir)}</span>
                </li>
              ))}
            </ul>
          )
        }
        return <p key={i}>{enLinea(lineas.join(' ').replace(/^#+\s*/, ''), provincias, alElegir)}</p>
      })}
    </div>
  )
}
