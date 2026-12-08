package ar.conversor.monedas

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Una cotización en pesos. [fecha] es la de la fuente, en ISO. */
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

/** Las cotizaciones del dólar por casa (oficial, blue, bolsa, tarjeta...) y la del real, obtenidas en [obtenido]. */
class Datos(val dolares: Map<String, Cotizacion>, val real: Cotizacion, val obtenido: Long)

/** La fuente respondió, pero con un error o con datos que no se entienden. */
class FuenteInvalida(mensaje: String) : Exception(mensaje)

/** Las cotizaciones de DolarApi.com: gratuita y sin clave. */
object Fuente {

    const val BASE_DOLARAPI = "https://dolarapi.com/v1/"
    private const val ESPERA_MS = 8000

    /** Dirección de la API; las pruebas la cambian por un servidor local. */
    @Volatile
    internal var base = BASE_DOLARAPI

    /** Lo que devolvió la fuente, tal cual, para guardarlo como la última cotización. */
    class Respuesta(val dolares: String, val real: String)

    /** Lanza [IOException] si no hay conexión y [FuenteInvalida] si la fuente responde mal. */
    fun descargar(): Respuesta = Respuesta(pedir(base + "dolares"), pedir(base + "cotizaciones/brl"))

    /** Lanza [FuenteInvalida] si el JSON no tiene lo que se espera. */
    fun leer(dolares: String, real: String, obtenido: Long): Datos {
        try {
            val lista = JSONArray(dolares)
            val porCasa = HashMap<String, Cotizacion>(lista.length())
            for (i in 0 until lista.length()) {
                val dolar = lista.getJSONObject(i)
                porCasa[dolar.getString("casa")] = cotizacion(dolar)
            }
            if (porCasa.isEmpty()) throw FuenteInvalida("No vino ninguna cotización del dólar")
            return Datos(porCasa, cotizacion(JSONObject(real)), obtenido)
        } catch (e: JSONException) {
            throw FuenteInvalida("JSON inesperado: ${e.message}")
        }
    }

    private fun cotizacion(json: JSONObject): Cotizacion {
        val venta = json.getDouble("venta")
        if (venta.isNaN() || venta <= 0) throw FuenteInvalida("Venta inválida: $venta")
        return Cotizacion(json.optDouble("compra"), venta, json.optString("fechaActualizacion"))
    }

    private fun pedir(url: String): String {
        val conexion = URL(url).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = ESPERA_MS
            conexion.readTimeout = ESPERA_MS
            conexion.useCaches = false
            conexion.setRequestProperty("Accept", "application/json")
            val codigo = conexion.responseCode
            if (codigo != HttpURLConnection.HTTP_OK) throw FuenteInvalida("HTTP $codigo en $url")
            return conexion.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conexion.disconnect()
        }
    }
}
