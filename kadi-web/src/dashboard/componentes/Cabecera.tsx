import { AnimatePresence, motion } from 'motion/react'
import { resumenSemana } from '../../datos/resumen'
import { useTablero } from '../estado'
import { Icono, ICONOS } from './Icono'
import { Segmentado } from './Segmentado'

/** Cabecera del panel, pegada arriba al bajar: la sección y los controles que valen para todo el dashboard. */
export function Cabecera() {
  const { seccion, enfermedad, setEnfermedad, horizonte, setHorizonte, riesgo, enVivo } = useTablero()
  const primera = riesgo.datos?.[0]
  const rango = riesgo.datos?.length ? resumenSemana(riesgo.datos).rango : null

  return (
    <header className="sticky top-0 z-30 -mx-px rounded-t-[1.75rem] border-b border-white/[0.06] bg-[rgb(8_8_8/0.72)] px-7 pb-5 pt-6 backdrop-blur-xl 2xl:px-9">
      <div className="flex flex-wrap items-end justify-between gap-x-8 gap-y-4">
        <div className="min-w-0">
          <AnimatePresence mode="wait" initial={false}>
            <motion.div key={seccion.id} initial={{ opacity: 0, y: 6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}>
              <h1 className="text-[1.9rem] font-medium leading-tight tracking-[-0.03em] text-tinta">{seccion.nombre}</h1>
              <p className="mt-1 max-w-[46rem] text-[0.86rem] text-tinta-2">{seccion.descripcion}</p>
            </motion.div>
          </AnimatePresence>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Segmentado etiqueta="Enfermedad" valor={enfermedad} alCambiar={setEnfermedad}
            opciones={[{ valor: 'dengue', texto: 'Dengue' }, { valor: 'leptospirosis', texto: 'Leptospirosis' }]} />
          <Segmentado etiqueta="Semanas de anticipación" valor={horizonte ?? primera?.horizonte ?? 3} alCambiar={setHorizonte}
            opciones={[2, 3, 4].map(h => ({ valor: h, texto: `${h} sem`, titulo: `Pronóstico a ${h} semanas` }))} />
          <a href="/api/boletin" target="_blank" rel="noreferrer"
            className="flex h-[2.4rem] items-center gap-2 rounded-full bg-tinta px-4 text-[0.8rem] font-medium text-negro shadow-[0_4px_18px_-6px_rgb(255_255_255/0.45)] transition-transform duration-200 hover:-translate-y-px active:translate-y-0">
            <Icono d={ICONOS.descarga} className="size-[0.95rem]" grosor={1.6} />
            Boletín PDF
          </a>
          <span className="cifra flex h-[2.4rem] items-center gap-2 rounded-full border border-white/[0.08] bg-white/[0.03] px-3.5 text-[0.74rem] text-tinta-2"
            title={enVivo.conectado ? 'Conectado al WebSocket de alertas' : 'Sin conexión al WebSocket de alertas'}>
            <span className="relative flex size-2">
              {enVivo.conectado && <span className="absolute inset-0 animate-ping rounded-full bg-verde opacity-60" />}
              <span className={`relative size-2 rounded-full ${enVivo.conectado ? 'bg-verde' : 'bg-tinta-3'}`} />
            </span>
            {enVivo.conectado ? 'En vivo' : 'Sin conexión'}
          </span>
        </div>
      </div>
      {rango && (
        <p className="cifra mt-3 text-[0.72rem] uppercase tracking-[0.06em] text-tinta-3">
          Pronóstico para la semana {rango} · a {primera?.horizonte} semanas
        </p>
      )}
    </header>
  )
}
