import { createContext, type ReactNode, useContext, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { type Consulta, useConsulta } from './datos/consulta'
import { type EnVivo, useAlertasEnVivo } from './datos/enVivo'
import type { Enfermedad, RiesgoProvincia } from './datos/tipos'
import { type IdSeccion, type Seccion, seccionPorId } from './secciones'

interface Tablero {
  seccion: Seccion
  ir: (id: IdSeccion) => void
  enfermedad: Enfermedad
  setEnfermedad: (e: Enfermedad) => void
  /** null: el que da la API (las dos enfermedades apuntan a la misma semana) */
  horizonte: number | null
  setHorizonte: (h: number | null) => void
  /** Riesgo de las 24 provincias con la enfermedad y el horizonte elegidos */
  riesgo: Consulta<RiesgoProvincia[]>
  /** Provincia elegida (código INEC); sin elegir, la primera del ranking */
  provincia: string | null
  elegirProvincia: (cod: string, abrir?: boolean) => void
  /** Provincias que nombró el chat, iluminadas en el mapa */
  resaltadas: string[]
  setResaltadas: (cods: string[]) => void
  enVivo: EnVivo
  chat: { abierto: boolean; pregunta: string | null }
  abrirChat: (pregunta?: string) => void
  cerrarChat: () => void
}

const Contexto = createContext<Tablero | null>(null)

export const rutaRiesgo = (enfermedad: Enfermedad, horizonte: number | null) =>
  `/api/riesgo?enfermedad=${enfermedad}${horizonte ? `&horizonte=${horizonte}` : ''}`

export function ProveedorTablero({ children }: { children: ReactNode }) {
  const { seccion: idSeccion } = useParams()
  const navegar = useNavigate()
  const [enfermedad, setEnfermedad] = useState<Enfermedad>('dengue')
  const [horizonte, setHorizonte] = useState<number | null>(null)
  // ?provincia=09 llega desde el mapa de la landing con la provincia ya elegida
  const [provinciaElegida, setProvincia] = useState<string | null>(() => new URLSearchParams(location.search).get('provincia'))
  const [resaltadas, setResaltadas] = useState<string[]>([])
  const [chat, setChat] = useState<{ abierto: boolean; pregunta: string | null }>({ abierto: false, pregunta: null })
  const riesgo = useConsulta<RiesgoProvincia[]>(rutaRiesgo(enfermedad, horizonte))
  const enVivo = useAlertasEnVivo()

  const valor = useMemo<Tablero>(() => {
    const ir = (id: IdSeccion) => navegar(`/dashboard/${id}`)
    return {
      seccion: seccionPorId(idSeccion),
      ir,
      enfermedad, setEnfermedad,
      horizonte, setHorizonte,
      riesgo,
      provincia: provinciaElegida ?? riesgo.datos?.[0]?.cod_provincia ?? null,
      elegirProvincia: (cod, abrir = false) => { setProvincia(cod); if (abrir) ir('provincia') },
      resaltadas, setResaltadas,
      enVivo,
      chat,
      abrirChat: pregunta => setChat({ abierto: true, pregunta: pregunta ?? null }),
      cerrarChat: () => setChat({ abierto: false, pregunta: null }),
    }
  }, [idSeccion, navegar, enfermedad, horizonte, riesgo, provinciaElegida, resaltadas, enVivo, chat])

  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>
}

export function useTablero(): Tablero {
  const t = useContext(Contexto)
  if (!t) throw new Error('useTablero fuera de ProveedorTablero')
  return t
}
