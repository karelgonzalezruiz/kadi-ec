import { motion } from 'motion/react'
import { Boton } from '../componentes/Boton'
import { QrTelegram } from '../componentes/QrTelegram'

/** Llamado final hacia el dashboard. */
export function Cierre() {
  return (
    <section className="relative overflow-hidden px-[clamp(20px,4vw,80px)] py-[clamp(120px,14vw,260px)]">
      <motion.div initial={{ opacity: 0, y: 30 }} whileInView={{ opacity: 1, y: 0 }} viewport={{ once: true, amount: 0.5 }}
        transition={{ duration: 0.9, ease: [0.22, 1, 0.36, 1] }} className="relative mx-auto max-w-[max(1920px,88vw)] text-center">
        <h2 className="titular mx-auto max-w-[13em] text-balance text-[clamp(44px,5.6vw,190px)]">Que la próxima lluvia no te tome por sorpresa</h2>
        <div className="mt-12 flex flex-wrap justify-center gap-3">
          <Boton href="/dashboard" flecha>Ver dashboard</Boton>
          <Boton variante="cristal" href="https://t.me/kadi_alertas_bot">Avisos por Telegram</Boton>
        </div>
        {/* En la computadora: el QR abre el bot en el teléfono (en el teléfono basta el botón) */}
        <div className="mt-10 hidden items-center justify-center gap-4 lg:flex">
          <QrTelegram className="size-28" />
          <p className="max-w-[16em] text-left text-[15px] leading-relaxed text-texto-2">Escanea con el teléfono para abrir el bot de Telegram.</p>
        </div>
      </motion.div>
    </section>
  )
}
