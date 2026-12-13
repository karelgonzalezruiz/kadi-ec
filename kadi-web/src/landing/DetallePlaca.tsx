import type { ReactNode } from 'react'

/** Área impresa de la placa, dentro del marco (en el plano de la placa, de 260 × 260). */
const MIN = 16
const MAX = 244
const MEDIDA = MAX - MIN

const fino = { fill: 'none', stroke: 'currentColor', vectorEffect: 'non-scaling-stroke' } as const

/** Ingesta: los datos crudos entran como dos códigos de barras y el fondo lleva las marcas de las gacetas. */
function Ingesta() {
  const barras = (u: number, ancho: number, alReves: boolean) => {
    const lista: ReactNode[] = []
    // Las barras se angostan de un extremo al otro; la segunda fila, en sentido contrario
    for (let v = 6, i = 0; v < MEDIDA - 8; i++) {
      const largo = Math.max(1.4, 15 * (1 - v / MEDIDA) ** 1.15 + (i % 3 === 1 ? 1.6 : 0))
      lista.push(<rect key={i} x={u} y={alReves ? MAX - v - largo : MIN + v} width={ancho} height={largo} />)
      v += largo + 2.4
    }
    return lista
  }
  const marcas: ReactNode[] = []
  for (let u = 34; u < 130; u += 18) {
    for (let v = 34; u + v < 160; v += 18) marcas.push(<path key={`${u}-${v}`} d={`M${u - 2.6},${v - 2.6}l5.2,5.2m0,-5.2l-5.2,5.2`} />)
  }
  return (
    <>
      <g {...fino} strokeOpacity=".4">{marcas}</g>
      <path d={`M210,${MIN}V${MAX}M227,${MIN}V${MAX}`} {...fino} strokeOpacity=".4" />
      <g fill="currentColor" fillOpacity=".72">{barras(213.5, 10, false)}{barras(230.5, 10, true)}</g>
    </>
  )
}

/** Batch: los bloques de HDFS repartidos en los dos bordes del frente; los llenos son las réplicas. */
function Batch() {
  const LADO_BLOQUE = 11
  const paso = MEDIDA / 16
  const bloques: ReactNode[] = []
  const poner = (u: number, v: number, n: number) => {
    const lleno = [0.72, 0, 0.28, 0, 0.5, 0, 0][n % 7]
    bloques.push(<rect key={`${u}-${v}`} x={u} y={v} width={LADO_BLOQUE} height={LADO_BLOQUE} rx="1.5"
      fill="currentColor" fillOpacity={lleno} stroke="currentColor" strokeOpacity=".45" vectorEffect="non-scaling-stroke" />)
  }
  for (let fila = 0; fila < 2; fila++) {
    const borde = MAX - paso * (fila + 1) + (paso - LADO_BLOQUE) / 2
    for (let i = 0; i < 16; i++) {
      const largo = MIN + i * paso + (paso - LADO_BLOQUE) / 2
      poner(borde, largo, i * 3 + fila * 5)
      if (i < 16 - 2) poner(largo, borde, i * 5 + fila * 3 + 1)
    }
  }
  return <>{bloques}</>
}

/** Modelo: curvas de nivel de la probabilidad en dos esquinas, con las semanas como puntos a cada lado del umbral. */
function Modelo() {
  const arco = (c: number, r: number) => c === MIN ? `M${c + r},${c}A${r},${r} 0 0 1 ${c},${c + r}` : `M${c - r},${c}A${r},${r} 0 0 1 ${c},${c - r}`
  const puntos: [number, number, boolean][] = [[30, 34, true], [48, 26, true], [27, 58, true], [46, 48, false], [70, 31, false],
    [231, 226, true], [212, 234, true], [234, 203, true], [216, 211, false], [193, 231, false], [229, 181, false]]
  return (
    <>
      <g {...fino}>
        {[46, 58, 70, 82].map((r, i) => (
          <g key={r} strokeOpacity={0.8 - i * 0.17} strokeDasharray={i === 3 ? '3 4' : undefined}>
            <path d={arco(MIN, r)} vectorEffect="non-scaling-stroke" /><path d={arco(MAX, r)} vectorEffect="non-scaling-stroke" />
          </g>
        ))}
      </g>
      {puntos.map(([u, v, brote]) => (
        <circle key={`${u}-${v}`} cx={u} cy={v} r="2.6" {...fino} fill={brote ? 'currentColor' : 'none'} strokeOpacity=".7" fillOpacity=".7" />
      ))}
    </>
  )
}

/** Streaming: tres particiones de Kafka por las que corren los mensajes; solo se mueven en la capa activa. */
function Streaming({ activa }: { activa: boolean }) {
  const carriles = [{ v: 213, trazo: '16 10 5 10 5 22', t: 3.4 }, { v: 225, trazo: '7 8 24 14 7 8', t: 4.6 }, { v: 237, trazo: '5 9 5 9 18 22', t: 2.8 }]
  return (
    <>
      <path d={`M${MIN},207H${MAX}M${MIN},219H${MAX}M${MIN},231H${MAX}`} {...fino} strokeOpacity=".35" />
      {carriles.map(c => (
        <path key={c.v} d={`M${MIN + 5},${c.v}H${MAX - 5}`} {...fino} vectorEffect={undefined} strokeWidth="5" strokeOpacity=".72" strokeDasharray={c.trazo}
          style={activa ? { animation: `mensajes ${c.t}s linear infinite` } : undefined} />
      ))}
    </>
  )
}

/** Servicio: las pistas dobles que se cruzan y los contactos de un conector, por donde la API entrega los datos. */
function Servicio() {
  return (
    <>
      <path d={`M24,${MIN}V${MAX}M30,${MIN}V${MAX}M${MIN},230H${MAX}M${MIN},236H${MAX}`} {...fino} strokeOpacity=".5" />
      <rect x="24" y="230" width="6" height="6" fill="currentColor" fillOpacity=".8" />
      <g fill="currentColor" fillOpacity=".68">
        {Array.from({ length: 14 }, (_, i) => <rect key={i} x={i % 4 === 3 ? 226 : 219} y={25 + i * 14.4} width={i % 4 === 3 ? 18 : 25} height="7" rx="1" />)}
      </g>
      <g {...fino} strokeOpacity=".5">
        {[44, 58, 72].map((p, i) => <path key={p} d={`M${p},${MIN}V${40 + i * 4}L${p + 10},${50 + i * 4}`} vectorEffect="non-scaling-stroke" />)}
      </g>
      {[44, 58, 72].map((p, i) => <circle key={p} cx={p + 11.5} cy={51.5 + i * 4} r="2.2" {...fino} strokeOpacity=".7" />)}
    </>
  )
}

/** Lo que distingue a cada capa además de sus logos: un grabado fino que cuenta qué hace esa fase. */
export function DetallePlaca({ indice, activa }: { indice: number; activa: boolean }) {
  return [<Ingesta key="i" />, <Batch key="b" />, <Modelo key="m" />, <Streaming key="s" activa={activa} />, <Servicio key="v" />][indice] ?? null
}
