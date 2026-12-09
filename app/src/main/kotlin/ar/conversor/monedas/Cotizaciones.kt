package ar.conversor.monedas

/** Qué valor de cada cotización se usa para convertir. */
enum class Valor { PROMEDIO, COMPRA, VENTA }

/** Una cotización en pesos. [fecha] es la de la fuente, en ISO (vacía si no la informa). */
class Cotizacion(val compra: Double, val venta: Double, val fecha: String) {

    /** La compra, si la fuente la informó. */
    val compraValida: Double? get() = compra.takeIf { it > 0 }

    /** El valor con el que se convierte; null si hace falta la compra y la fuente no la informó. */
    fun valor(tipo: Valor): Double? = when (tipo) {
        Valor.VENTA -> venta
        Valor.COMPRA -> compraValida
        Valor.PROMEDIO -> compraValida?.let { (it + venta) / 2 }
    }
}

/** DolarApi: los tipos de dólar (por casa: oficial, blue, bolsa...) y las cotizaciones oficiales (por código de moneda). */
class Argentina(val dolares: Map<String, Cotizacion>, val oficiales: Map<String, Cotizacion>, val obtenido: Long)

/** ExchangeRate-API: unidades de cada moneda por dólar. [actualizado] y [proxima]: cuándo actualizó la fuente y cuándo lo vuelve a hacer. */
class Mundo(val porDolar: Map<String, Double>, val actualizado: Long, val proxima: Long, val obtenido: Long)

/** CriptoYa: la mediana de las compras y de las ventas de [exchanges] exchanges. */
class Cripto(val cotizacion: Cotizacion, val exchanges: Int, val obtenido: Long)

/** Todas las cotizaciones conocidas. Es inmutable: cuando llegan datos nuevos se arma otra. */
data class Cotizaciones(
    val argentina: Argentina? = null,
    val mundo: Mundo? = null,
    val criptos: Map<String, Cripto> = emptyMap(),
) {

    fun dolar(casa: String): Cotizacion? = argentina?.dolares?.get(casa)

    /** Cuántas unidades de [moneda] vale un dólar (solo las del resto del mundo). */
    fun porDolar(moneda: Moneda): Double? = mundo?.porDolar?.get(moneda.codigo)?.takeIf { it > 0 }

    /** Cuántos pesos vale una unidad de [moneda]; null si falta alguna cotización. */
    fun pesosPor(moneda: Moneda, casa: String, valor: Valor): Double? = when (moneda.origen) {
        Origen.PESO -> 1.0
        Origen.DOLAR -> dolar(casa)?.valor(valor)
        Origen.OFICIAL -> argentina?.oficiales?.get(moneda.codigo)?.valor(valor)
        Origen.CRIPTO -> criptos[moneda.codigo]?.cotizacion?.valor(valor)
        Origen.MUNDO -> {
            val pesosPorDolar = dolar(casa)?.valor(valor)
            val unidades = porDolar(moneda)
            if (pesosPorDolar == null || unidades == null) null else pesosPorDolar / unidades
        }
    }

    /** Convierte [monto] de [de] a [a], pasando por pesos; null si falta alguna cotización. */
    fun convertir(monto: Double, de: Moneda, a: Moneda, casa: String, valor: Valor): Double? {
        val pesosOrigen = pesosPor(de, casa, valor) ?: return null
        val pesosDestino = pesosPor(a, casa, valor) ?: return null
        return monto * pesosOrigen / pesosDestino
    }

    /** Cuándo se obtuvo la cotización guardada más reciente; null si no hay ninguna. */
    fun ultimaObtenida(): Long? =
        (listOfNotNull(argentina?.obtenido, mundo?.obtenido) + criptos.values.map { it.obtenido }).maxOrNull()
}
