import { useEffect, useState } from 'react'

/** Id de la sección que cruza la franja central de la pantalla, o null si ninguna. */
export function useSeccionActiva(ids: string[]): string | null {
  const [activa, setActiva] = useState<string | null>(null)
  const clave = ids.join(',')
  useEffect(() => {
    const visibles = new Set<string>()
    const observador = new IntersectionObserver(entradas => {
      for (const e of entradas) {
        if (e.isIntersecting) visibles.add(e.target.id)
        else visibles.delete(e.target.id)
      }
      // La última en el orden de la página entre las visibles: la que se está leyendo.
      setActiva(clave.split(',').filter(id => visibles.has(id)).at(-1) ?? null)
    }, { rootMargin: '-45% 0px -50% 0px' })
    for (const id of clave.split(',')) {
      const el = document.getElementById(id)
      if (el) observador.observe(el)
    }
    return () => observador.disconnect()
  }, [clave])
  return activa
}
