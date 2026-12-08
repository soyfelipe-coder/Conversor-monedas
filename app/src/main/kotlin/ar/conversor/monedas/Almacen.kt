package ar.conversor.monedas

import android.annotation.SuppressLint
import android.content.Context

/**
 * Lo único que la app guarda en el teléfono: la última cotización obtenida (para usarla sin conexión),
 * el tipo de dólar y el valor elegidos. Los montos que se escriben no se guardan.
 *
 * Escribe con commit y no con apply: al cerrar, la app termina su proceso y una escritura
 * en segundo plano se perdería.
 */
@SuppressLint("ApplySharedPref")
class Almacen(contexto: Context) {

    private val preferencias = contexto.getSharedPreferences("cotizaciones", Context.MODE_PRIVATE)

    /** La última cotización guardada, o null si todavía no hay ninguna. */
    fun cargar(): Datos? {
        val dolares = preferencias.getString(DOLARES, null) ?: return null
        val real = preferencias.getString(REAL, null) ?: return null
        return runCatching { Fuente.leer(dolares, real, preferencias.getLong(OBTENIDO, 0)) }.getOrNull()
    }

    fun guardar(respuesta: Fuente.Respuesta, obtenido: Long) {
        preferencias.edit()
            .putString(DOLARES, respuesta.dolares)
            .putString(REAL, respuesta.real)
            .putLong(OBTENIDO, obtenido)
            .commit()
    }

    var casa: String
        get() = preferencias.getString(CASA, null) ?: CASA_POR_DEFECTO
        set(valor) {
            preferencias.edit().putString(CASA, valor).commit()
        }

    var valor: Valor
        get() = preferencias.getString(VALOR, null)?.let { guardado -> Valor.entries.firstOrNull { it.name == guardado } }
            ?: Valor.PROMEDIO
        set(nuevo) {
            preferencias.edit().putString(VALOR, nuevo.name).commit()
        }

    private companion object {
        const val DOLARES = "dolares"
        const val REAL = "real"
        const val OBTENIDO = "obtenido"
        const val CASA = "casa"
        const val VALOR = "valor"
        const val CASA_POR_DEFECTO = "oficial"
    }
}
