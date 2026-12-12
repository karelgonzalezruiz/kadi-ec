import { motion } from 'motion/react'
import { useEffect, useState, type ReactNode } from 'react'
import { Caratula } from '../componentes/marca/Caratula'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { CaratulaBoletin } from './CaratulaBoletin'

/** ¿Ya está el informe en public/informe.pdf? (Si no, el servidor responde con la página, no con un PDF.) */
function useInformeDisponible() {
  const [disponible, setDisponible] = useState(false)
  useEffect(() => {
    fetch('/informe.pdf', { method: 'HEAD' })
      .then(r => setDisponible(r.ok && (r.headers.get('content-type') ?? '').includes('pdf')))
      .catch(() => setDisponible(false))
  }, [])
  return disponible
}

const HOJA = 'w-full rounded-[3px] shadow-[0_0_0_1px_rgb(255_255_255/0.14)] transition-transform duration-500 ease-salida group-hover:-translate-y-1.5'

/** Un documento: su carátula a la izquierda y de qué trata a la derecha. Con enlace, la tarjeta entera lo abre. */
function Documento({ titulo, resumen, href, accion, caratula }: {
  titulo: string; resumen: string; href?: string; accion: string; caratula: ReactNode
}) {
  return (
    <motion.article initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, amount: 0.3 }}
      transition={{ duration: 0.7, ease: [0.22, 1, 0.36, 1] }}
      className="tarjeta group grid grid-cols-1 grid-rows-[auto_1fr] sm:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)] sm:grid-rows-1 md:max-lg:grid-cols-1 md:max-lg:grid-rows-[auto_1fr]">
      <div className="m-2 grid place-items-center rounded-[1rem] bg-[radial-gradient(120%_90%_at_50%_0%,rgb(255_255_255/0.05),rgb(255_255_255/0.01)_60%)] px-[12%] py-[9%] sm:mr-0 md:max-lg:mr-2">
        {caratula}
      </div>
      <div className="flex flex-col p-6 sm:p-8 2xl:p-10">
        <h3 className="titular text-balance text-[clamp(26px,2vw,54px)] leading-[1.08]">{titulo}</h3>
        <p className="mt-4 flex-1 text-[15px] leading-relaxed text-texto-2 2xl:text-[17px]">{resumen}</p>
        {href ? (
          <a href={href} target="_blank" rel="noreferrer"
            className="mt-8 inline-flex items-center gap-2 self-start text-[15px] font-medium text-texto transition-colors after:absolute after:inset-0 after:rounded-[inherit] hover:text-texto-2 focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:outline-white 2xl:text-[16.5px]">
            {accion} <span className="transition-transform group-hover:translate-x-[3px]">↗</span>
          </a>
        ) : <p className="mt-8 text-[15px] text-texto-3 2xl:text-[16.5px]">{accion}</p>}
      </div>
    </motion.article>
  )
}

/** Los dos documentos de KADI: el boletín de la semana y el informe del proyecto. */
export function Blog() {
  const informe = useInformeDisponible()
  return (
    <Seccion id="blog">
      <Encabezado numero="06" nombre="Blog">Para leer con calma</Encabezado>
      <div className="mt-16 grid grid-cols-1 gap-5 md:grid-cols-2 2xl:gap-6">
        <Documento titulo="Boletín de esta semana"
          resumen="Mapa de riesgo, ranking de provincias y qué hacer en cada nivel, para las dos enfermedades. Se renueva cada semana con las gacetas del MSP."
          href="/api/boletin" accion="Abrir el PDF"
          caratula={<CaratulaBoletin className={HOJA} />} />
        <Documento titulo="Informe final del proyecto"
          resumen="Arquitectura, datos, modelos y resultados de KADI, con la evaluación en 2025 y 2026."
          href={informe ? '/informe.pdf' : undefined} accion={informe ? 'Leer el informe' : 'Próximamente'}
          caratula={<Caratula contorno className={HOJA} titulo={['Informe', 'final del', 'proyecto']}
            dato="Procesamiento Masivo de Datos, UEES" detalle="Alerta temprana de dengue y leptospirosis en el Ecuador" />} />
      </div>
    </Seccion>
  )
}
