package ar.conversor.monedas

import java.util.EnumMap

enum class Moneda { ARS, BRL, USD }

/** Qué valor de cada cotización se usa para convertir. */
enum class Valor { PROMEDIO, COMPRA, VENTA }

object Conversor {

    /**
     * Convierte [monto] de la moneda [de] a las tres monedas, pasando por pesos.
     * [dolar] y [real] son los pesos que vale cada uno (con el [Valor] elegido).
     */
    fun convertir(monto: Double, de: Moneda, dolar: Double, real: Double): Map<Moneda, Double> {
        val pesos = when (de) {
            Moneda.ARS -> monto
            Moneda.BRL -> monto * real
            Moneda.USD -> monto * dolar
        }
        return EnumMap<Moneda, Double>(Moneda::class.java).apply {
            put(Moneda.ARS, pesos)
            put(Moneda.BRL, pesos / real)
            put(Moneda.USD, pesos / dolar)
        }
    }
}
