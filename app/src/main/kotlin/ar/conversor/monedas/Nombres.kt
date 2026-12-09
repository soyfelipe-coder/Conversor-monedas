package ar.conversor.monedas

import android.content.Context
import android.os.Build
import java.util.Currency
import java.util.Locale

/** Nombre y bandera de cada moneda. Las del resto del mundo toman el nombre en español que trae Android. */
class Nombres(private val contexto: Context) {

    fun nombre(moneda: Moneda): String =
        if (moneda.nombre != 0) contexto.getString(moneda.nombre)
        else runCatching { Currency.getInstance(moneda.codigo).getDisplayName(LOCALE) }.getOrDefault(moneda.codigo)
            .replaceFirstChar { it.titlecase(LOCALE) }

    companion object {
        val LOCALE: Locale = Locale.forLanguageTag("es-AR")

        /** La bandera del país, que son las dos primeras letras del código (EUR da la de la Unión Europea). */
        fun bandera(moneda: Moneda): String = when {
            // La moneda de emoji llegó con Android 11; antes, la bolsa de dinero.
            moneda.origen == Origen.CRIPTO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "🪙" else "💰"
            // Las que empiezan con X son de varios países (franco CFA, dólar del Caribe Oriental...).
            moneda.codigo.startsWith("X") -> "🌐"
            else -> moneda.codigo.take(2).map { letra -> String(Character.toChars(0x1F1E6 + (letra - 'A'))) }.joinToString("")
        }
    }
}
