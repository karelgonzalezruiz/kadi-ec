import { motion } from 'motion/react'
import { Boton } from '../componentes/Boton'
import { useDatosLanding } from '../datos/api'
import { resumenSemana } from '../datos/resumen'

/** Llamado final hacia el dashboard. */
export function Cierre() {
  const datos = useDatosLanding()
  const rango = datos ? resumenSemana(datos.riesgo.dengue).rango : null
  return (
    <section className="relative overflow-hidden px-[clamp(20px,5vw,96px)] py-[clamp(120px,14vw,260px)]">
      <div aria-hidden className="pointer-events-none absolute inset-0 bg-[radial-gradient(50%_60%_at_50%_100%,rgb(245_243_238/0.07),transparent_70%)]" />
      <motion.div initial={{ opacity: 0, y: 30 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, amount: 0.5 }}
        transition={{ duration: 0.9, ease: [0.22, 1, 0.36, 1] }} className="relative mx-auto max-w-[max(1680px,80vw)] text-center">
        <p className="rotulo text-[12px] text-texto-3 2xl:text-[13px]">{rango ? `Semana ${rango}` : ' '}</p>
        <h2 className="titular mx-auto mt-6 max-w-[12em] text-[clamp(44px,5.6vw,190px)]">Mira el riesgo de esta semana</h2>
        <div className="mt-12 flex flex-wrap justify-center gap-3">
          <Boton href="/dashboard" flecha="→">Ver dashboard</Boton>
          <Boton variante="cristal" href="https://t.me/kadi_alertas_bot">Avisos por Telegram</Boton>
        </div>
      </motion.div>
    </section>
  )
}
