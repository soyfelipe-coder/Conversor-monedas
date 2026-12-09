package ar.conversor.monedas

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** Números y fechas como se escriben en Argentina: 1.660,50 y 08/12 14:32. Se usa solo desde el hilo principal. */
object Formato {

    /** Dígitos de la parte entera que se pueden escribir en un campo. */
    private const val MAX_ENTEROS = 15

    /** Los decimales que se pueden llegar a mostrar en un valor menor que 1. */
    private const val MAX_MOSTRADOS = 8

    private val simbolos = DecimalFormatSymbols(Locale.ROOT).apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }
    private val formatos = HashMap<String, DecimalFormat>()
    private val diaYHora = DateTimeFormatter.ofPattern("dd/MM HH:mm")
    private val soloHora = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Para mostrar: 1.660,50. Con al menos [decimales] decimales (los de la moneda), o más si el valor
     * es menor que 1, para que se vean dos cifras: 0,0012 y no 0,00.
     */
    fun mostrar(valor: Double, decimales: Int = 2): String =
        formato("#,##0.00" + "#".repeat(decimalesPara(valor, decimales) - 2)).format(valor)

    /** Para mostrar con el signo: $ 1.660,50. */
    fun pesos(valor: Double): String = "$ " + mostrar(valor)

    /** Para editar, sin separador de miles ni decimales de más: 1660,5. */
    fun editable(valor: Double, decimales: Int = 2): String = formato("0." + "#".repeat(decimales)).format(valor)

    private fun decimalesPara(valor: Double, minimos: Int): Int {
        val absoluto = abs(valor)
        if (absoluto == 0.0 || absoluto >= 1 || absoluto.isNaN()) return minimos
        return max(minimos, min(MAX_MOSTRADOS, ceil(-log10(absoluto)).toInt() + 1))
    }

    private fun formato(patron: String): DecimalFormat =
        formatos.getOrPut(patron) { DecimalFormat(patron, simbolos).apply { roundingMode = RoundingMode.HALF_UP } }

    /** Lee lo que hay en un campo (con o sin separador de miles); null si está vacío. */
    fun leer(texto: String): Double? = texto.replace(".", "").replace(',', '.').toDoubleOrNull()

    /**
     * Deja en lo que se escribe solo dígitos y una coma decimal: el punto también cuenta como coma
     * (hay teclados que solo tienen punto), con hasta [MAX_ENTEROS] enteros y [maxDecimales] decimales.
     */
    fun normalizar(texto: String, maxDecimales: Int = 2): String {
        val limpio = StringBuilder(texto.length + 1)
        var coma = false
        var enteros = 0
        var decimales = 0
        for (c in texto) {
            when {
                c in '0'..'9' && !coma && enteros < MAX_ENTEROS -> { limpio.append(c); enteros++ }
                c in '0'..'9' && coma && decimales < maxDecimales -> { limpio.append(c); decimales++ }
                (c == ',' || c == '.') && !coma -> {
                    if (limpio.isEmpty()) limpio.append('0')
                    limpio.append(',')
                    coma = true
                }
            }
        }
        return limpio.toString()
    }

    /** Fecha ISO de la fuente (2026-12-08T16:06:00.000Z) en hora local: 08/12 13:06. Vacío si no se entiende. */
    fun diaYHora(iso: String, zona: ZoneId = ZoneId.systemDefault()): String =
        runCatching { diaYHora.format(Instant.parse(iso).atZone(zona)) }.getOrDefault("")

    fun diaYHora(milisegundos: Long, zona: ZoneId = ZoneId.systemDefault()): String =
        diaYHora.format(Instant.ofEpochMilli(milisegundos).atZone(zona))

    fun hora(milisegundos: Long, zona: ZoneId = ZoneId.systemDefault()): String =
        soloHora.format(Instant.ofEpochMilli(milisegundos).atZone(zona))
}
