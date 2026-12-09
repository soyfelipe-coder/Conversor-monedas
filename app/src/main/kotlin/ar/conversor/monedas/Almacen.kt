package ar.conversor.monedas

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences

/**
 * Lo único que la app guarda en el teléfono: la última cotización de cada fuente (para usarla sin conexión),
 * las monedas en pantalla, el tipo de dólar y el valor elegidos. Los montos que se escriben no se guardan.
 *
 * Escribe con commit y no con apply: al cerrar, la app termina su proceso y una escritura
 * en segundo plano se perdería.
 */
@SuppressLint("ApplySharedPref")
class Almacen(contexto: Context) {

    private val preferencias = contexto.getSharedPreferences("cotizaciones", Context.MODE_PRIVATE)

    fun cargarArgentina(): Argentina? {
        val dolares = preferencias.getString(DOLARES, null) ?: return null
        // Hasta la versión 1.1 solo se guardaba el real, como un objeto suelto con "moneda": "BRL".
        val oficiales = preferencias.getString(OFICIALES, null) ?: preferencias.getString(REAL_VIEJO, null)?.let { "[$it]" } ?: "[]"
        return runCatching { Fuente.leerArgentina(dolares, oficiales, preferencias.getLong(OBTENIDO, 0)) }.getOrNull()
    }

    fun guardarArgentina(respuesta: Fuente.RespuestaArgentina, obtenido: Long) = escribir {
        putString(DOLARES, respuesta.dolares).putString(OFICIALES, respuesta.oficiales).putLong(OBTENIDO, obtenido).remove(REAL_VIEJO)
    }

    fun cargarMundo(): Mundo? = leer(MUNDO) { texto, obtenido -> Fuente.leerMundo(texto, obtenido) }

    fun guardarMundo(texto: String, obtenido: Long) = guardar(MUNDO, texto, obtenido)

    fun cargarCripto(codigo: String): Cripto? = leer(CRIPTO + codigo) { texto, obtenido -> Fuente.leerCripto(texto, obtenido) }

    fun guardarCripto(codigo: String, texto: String, obtenido: Long) = guardar(CRIPTO + codigo, texto, obtenido)

    /** Las monedas en pantalla, en orden. Si lo guardado no sirve, las de siempre. */
    var monedas: List<Moneda>
        get() {
            val guardadas = preferencias.getString(MONEDAS, null)?.split(',')
                ?.mapNotNull { Catalogo.buscar(it) }?.distinctBy { it.codigo }?.take(Catalogo.MAXIMO)
            return if (guardadas == null || guardadas.size < Catalogo.MINIMO) Catalogo.POR_DEFECTO else guardadas
        }
        set(lista) = escribir { putString(MONEDAS, lista.joinToString(",") { it.codigo }) }

    var casa: String
        get() = preferencias.getString(CASA, null) ?: CASA_POR_DEFECTO
        set(nueva) = escribir { putString(CASA, nueva) }

    var valor: Valor
        get() = preferencias.getString(VALOR, null)?.let { guardado -> Valor.entries.firstOrNull { it.name == guardado } }
            ?: Valor.PROMEDIO
        set(nuevo) = escribir { putString(VALOR, nuevo.name) }

    private fun <T> leer(clave: String, lectura: (String, Long) -> T): T? {
        val texto = preferencias.getString(clave, null) ?: return null
        return runCatching { lectura(texto, preferencias.getLong(clave + SUFIJO_OBTENIDO, 0)) }.getOrNull()
    }

    private fun guardar(clave: String, texto: String, obtenido: Long) = escribir {
        putString(clave, texto).putLong(clave + SUFIJO_OBTENIDO, obtenido)
    }

    private fun escribir(cambios: SharedPreferences.Editor.() -> Unit) {
        val editor = preferencias.edit()
        editor.cambios()
        editor.commit()
    }

    private companion object {
        const val DOLARES = "dolares"
        const val OFICIALES = "oficiales"
        const val REAL_VIEJO = "real"
        const val OBTENIDO = "obtenido"
        const val MUNDO = "mundo"
        const val CRIPTO = "cripto_"
        const val SUFIJO_OBTENIDO = "_obtenido"
        const val MONEDAS = "monedas"
        const val CASA = "casa"
        const val VALOR = "valor"
        const val CASA_POR_DEFECTO = "oficial"
    }
}
