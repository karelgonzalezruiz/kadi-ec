import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useState, type ReactNode } from 'react'
import { Seccion } from '../componentes/Seccion'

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

function Entrada({ etiqueta, fecha, titulo, resumen, accion, portada }: {
  etiqueta: string; fecha: string; titulo: string; resumen: ReactNode; accion: ReactNode; portada: ReactNode
}) {
  return (
    <motion.article initial={{ opacity: 0, y: 24 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, amount: 0.3 }}
      transition={{ duration: 0.7, ease: [0.22, 1, 0.36, 1] }}
      className="tarjeta group flex flex-col">
      <div className="relative m-2 mb-0 aspect-[16/10] overflow-hidden rounded-[0.9rem] border border-white/[0.05] bg-[radial-gradient(120%_90%_at_50%_0%,rgb(255_255_255/0.05),rgb(255_255_255/0.01)_60%)]">{portada}</div>
      <div className="flex flex-1 flex-col p-6 2xl:p-8">
        <p className="rotulo flex justify-between text-[11px] text-texto-3 2xl:text-[12px]"><span>{etiqueta}</span><span>{fecha}</span></p>
        <h3 className="titular mt-4 text-[clamp(24px,1.6vw,44px)] leading-[1.1]">{titulo}</h3>
        <div className="mt-3 flex-1 text-[14.5px] leading-relaxed text-texto-2 2xl:text-[17px]">{resumen}</div>
        <div className="mt-6">{accion}</div>
      </div>
    </motion.article>
  )
}

const ENLACE = 'rotulo inline-flex items-center gap-2 text-[12px] text-texto transition-colors hover:text-texto-2 2xl:text-[13px]'

/** Informe, boletín y nota de método. */
export function Blog() {
  const informe = useInformeDisponible()
  const [metodo, setMetodo] = useState(false)
  return (
    <Seccion id="blog">
      <h2 className="titular max-w-[12em] text-[clamp(36px,3.6vw,120px)]">Para leer con calma</h2>
      <div className="mt-16 grid grid-cols-1 gap-5 md:grid-cols-3">
        <Entrada etiqueta="Informe" fecha="Diciembre 2026" titulo="Informe final del proyecto"
          resumen="Arquitectura, datos, modelos y resultados de KADI, con la evaluación en 2025 y 2026."
          accion={informe
            ? <a href="/informe.pdf" target="_blank" rel="noreferrer" className={ENLACE}>Leer el informe <span className="transition-transform group-hover:translate-x-[3px]">→</span></a>
            : <span className="rotulo text-[12px] text-texto-3">Próximamente</span>}
          portada={
            <div className="absolute inset-0 grid place-items-center bg-[radial-gradient(60%_70%_at_50%_40%,rgb(255_255_255/0.06),transparent)]">
              <div className="aspect-[3/4] w-[34%] rounded-[2px] border border-texto-3/60 bg-fondo p-[6%] shadow-[0_30px_60px_-20px_rgb(0_0_0/0.9)] transition-transform duration-500 group-hover:-translate-y-1.5 group-hover:rotate-[-1.5deg]">
                <p className="rotulo text-[clamp(5px,0.35vw,9px)] text-texto-3">UEES · 2026</p>
                <p className="titular mt-[18%] text-[clamp(11px,0.9vw,24px)] leading-tight">KADI</p>
                <p className="mt-1 text-[clamp(5px,0.4vw,10px)] leading-snug text-texto-2">Alerta temprana de dengue y leptospirosis en Ecuador</p>
              </div>
            </div>
          } />
        <Entrada etiqueta="Boletín" fecha="Cada semana" titulo="Boletín de esta semana"
          resumen="Mapa de riesgo, ranking y recomendaciones de las dos enfermedades, en PDF de tres páginas."
          accion={<a href="/api/boletin" target="_blank" rel="noreferrer" className={ENLACE}>Abrir el PDF <span className="transition-transform group-hover:translate-x-[3px]">↗</span></a>}
          portada={
            <div className="absolute inset-0 grid place-items-center">
              <div className="relative h-[72%] w-[64%]">
                {[2, 1, 0].map(i => (
                  <div key={i} className="absolute inset-0 rounded-[2px] border border-texto-3/50 bg-fondo transition-transform duration-500"
                    style={{ transform: `translate(${i * 10}px, ${i * -10}px)` }}>
                    {i === 0 && (
                      <div className="grid h-full grid-cols-[1fr_1.2fr] gap-[6%] p-[7%]">
                        <div className="grid grid-cols-6 content-start gap-[3px]">
                          {Array.from({ length: 42 }, (_, k) => (
                            <span key={k} className="aspect-square rounded-full"
                              style={{ background: [9, 10, 15, 16, 21].includes(k) ? 'var(--color-riesgo-alto)' : [3, 4, 22, 27, 28].includes(k) ? 'var(--color-riesgo-medio)' : 'var(--color-riesgo-bajo)' }} />
                          ))}
                        </div>
                        <div className="space-y-[10%] pt-[4%]">
                          {[90, 70, 80, 55, 65].map((w, k) => <span key={k} className="block h-[3px] bg-texto-3/60" style={{ width: `${w}%` }} />)}
                        </div>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          } />
        <Entrada etiqueta="Metodología" fecha="Nota" titulo="Cómo decidimos qué es un brote"
          resumen={
            <>
              <p>Hay brote cuando los casos de la semana superan el canal endémico: la media histórica de esa semana en la provincia más dos desviaciones estándar.</p>
              <AnimatePresence initial={false}>
                {metodo && (
                  <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} className="overflow-hidden">
                    <p className="mt-3">Pedimos además al menos 2 casos, porque en provincias donde casi nunca hay, uno solo ya cruzaría el umbral. El canal se calcula solo con los años de entrenamiento.</p>
                    <p className="mt-3">Al elegir el modelo priorizamos el recall: una alerta de más cuesta una visita; un brote sin aviso cuesta semanas de contagios.</p>
                  </motion.div>
                )}
              </AnimatePresence>
            </>
          }
          accion={<button type="button" onClick={() => setMetodo(v => !v)} aria-expanded={metodo} className={ENLACE}>{metodo ? 'Leer menos' : 'Seguir leyendo'} <span className={`transition-transform ${metodo ? 'rotate-180' : ''}`}>↓</span></button>}
          portada={
            <svg viewBox="0 0 320 200" className="absolute inset-0 h-full w-full" aria-hidden>
              <path d="M20,150 C60,140 90,120 120,128 C150,136 170,112 200,104 C230,96 260,102 300,96 L300,180 L20,180 Z" fill="rgb(255 255 255 / 0.05)" />
              <path d="M20,150 C60,140 90,120 120,128 C150,136 170,112 200,104 C230,96 260,102 300,96" fill="none" stroke="rgb(255 255 255 / 0.35)" strokeDasharray="3 4" />
              <path d="M20,170 L60,166 L90,160 L120,150 L150,120 L170,70 L190,58 L210,90 L240,140 L270,158 L300,164" fill="none" stroke="#FFFFFF" strokeWidth="1.6" />
              <circle cx="170" cy="70" r="4" fill="var(--color-riesgo-alto)" />
              <circle cx="190" cy="58" r="4" fill="var(--color-riesgo-alto)" />
              <text x="296" y="88" textAnchor="end" fontSize="9" fill="rgb(255 255 255 / 0.5)" style={{ fontFamily: 'var(--font-mono)', letterSpacing: '0.08em' }}>MEDIA + 2 DE</text>
            </svg>
          } />
      </div>
    </Seccion>
  )
}
