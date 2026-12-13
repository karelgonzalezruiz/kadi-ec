import { Caratula } from '../componentes/marca/Caratula'
import { useDatosLanding } from '../datos/api'
import { avisoAtraso, ultimaSemana } from '../datos/resumen'
import { inicioSemana, rangoSemana } from '../datos/semanas'

/** La carátula del boletín de esta semana, igual a la primera página del PDF. */
export function CaratulaBoletin({ className }: { className?: string }) {
  const datos = useDatosLanding()
  const semana = datos && ultimaSemana(datos.riesgo)
  return (
    <Caratula className={className} titulo={['Boletín', 'epidemiológico', 'semanal']}
      numero={semana ? `N.º ${semana.semana}-${semana.anio}` : undefined}
      dato={semana ? `Semana ${semana.semana}, ${rangoSemana(inicioSemana(semana.anio, semana.semana))}` : undefined}
      detalle="Dengue y leptospirosis en las 24 provincias del Ecuador"
      aviso={datos ? avisoAtraso(datos.riesgo) : undefined} />
  )
}
