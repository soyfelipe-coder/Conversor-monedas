package ar.conversor.monedas

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Números y fechas como se escriben en Argentina: 1.660,50 y 08/12 14:32. Se usa solo desde el hilo principal. */
object Formato {

    /** Dígitos de la parte entera que se pueden escribir en un campo. */
    private const val MAX_ENTEROS = 12
    private const val MAX_DECIMALES = 2

    private val simbolos = DecimalFormatSymbols(Locale.ROOT).apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }
    private val conMiles = DecimalFormat("#,##0.00", simbolos).apply { roundingMode = RoundingMode.HALF_UP }
    private val simple = DecimalFormat("0.##", simbolos).apply { roundingMode = RoundingMode.HALF_UP }
    private val diaYHora = DateTimeFormatter.ofPattern("dd/MM HH:mm")
    private val soloHora = DateTimeFormatter.ofPattern("HH:mm")

    /** Para mostrar: 1.660,50. */
    fun mostrar(valor: Double): String = conMiles.format(valor)

    /** Para mostrar con el signo: $ 1.660,50. */
    fun pesos(valor: Double): String = "$ " + mostrar(valor)

    /** Para editar, sin separador de miles ni decimales de más: 1660,5. */
    fun editable(valor: Double): String = simple.format(valor)

    /** Lee lo que hay en un campo (con o sin separador de miles); null si está vacío. */
    fun leer(texto: String): Double? = texto.replace(".", "").replace(',', '.').toDoubleOrNull()

    /**
     * Deja en lo que se escribe solo dígitos y una coma decimal: el punto también cuenta como coma
     * (hay teclados que solo tienen punto), con hasta [MAX_ENTEROS] enteros y [MAX_DECIMALES] decimales.
     */
    fun normalizar(texto: String): String {
        val limpio = StringBuilder(texto.length + 1)
        var coma = false
        var enteros = 0
        var decimales = 0
        for (c in texto) {
            when {
                c in '0'..'9' && !coma && enteros < MAX_ENTEROS -> { limpio.append(c); enteros++ }
                c in '0'..'9' && coma && decimales < MAX_DECIMALES -> { limpio.append(c); decimales++ }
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
