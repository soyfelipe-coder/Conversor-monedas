package ar.conversor.monedas

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Locale

/** La fuente respondió, pero con un error o con datos que no se entienden. */
class FuenteInvalida(mensaje: String) : Exception(mensaje)

/**
 * Las tres fuentes de cotizaciones, gratuitas y sin clave: DolarApi, ExchangeRate-API y CriptoYa.
 * Descargar lanza [IOException] si no hay conexión y [FuenteInvalida] si la fuente responde mal;
 * leer lanza [FuenteInvalida] si el JSON no tiene lo que se espera.
 */
object Fuente {

    const val DOLARAPI = "https://dolarapi.com/v1/"
    const val EXCHANGERATE = "https://open.er-api.com/v6/"
    const val CRIPTOYA = "https://criptoya.com/api/"
    private const val ESPERA_MS = 8000

    /** Los precios de un exchange que tienen más de un día respecto del más nuevo no se usan. */
    private const val ANTIGUEDAD_MAXIMA_S = 24 * 60 * 60L

    // Direcciones de las APIs; las pruebas las cambian por un servidor local.
    @Volatile
    internal var baseDolarApi = DOLARAPI

    @Volatile
    internal var baseMundo = EXCHANGERATE

    @Volatile
    internal var baseCripto = CRIPTOYA

    /** Lo que devolvió DolarApi, tal cual, para guardarlo como la última cotización. */
    class RespuestaArgentina(val dolares: String, val oficiales: String)

    fun descargarArgentina() = RespuestaArgentina(pedir(baseDolarApi + "dolares"), pedir(baseDolarApi + "cotizaciones"))

    fun descargarMundo(): String = pedir(baseMundo + "latest/USD")

    fun descargarCripto(codigo: String): String = pedir(baseCripto + codigo.lowercase(Locale.ROOT) + "/ars/1")

    fun leerArgentina(dolares: String, oficiales: String, obtenido: Long): Argentina = json {
        val porCasa = porClave(JSONArray(dolares), "casa")
        if (porCasa.isEmpty()) throw FuenteInvalida("DolarApi: no vino ninguna cotización del dólar")
        Argentina(porCasa, porClave(JSONArray(oficiales), "moneda"), obtenido)
    }

    fun leerMundo(texto: String, obtenido: Long): Mundo = json {
        val raiz = JSONObject(texto)
        if (raiz.optString("result") != "success") throw FuenteInvalida("ExchangeRate-API: ${raiz.optString("error-type")}")
        val tasas = raiz.getJSONObject("rates")
        val porDolar = HashMap<String, Double>(tasas.length())
        for (codigo in tasas.keys()) porDolar[codigo] = tasas.getDouble(codigo)
        Mundo(porDolar, raiz.getLong("time_last_update_unix") * 1000, raiz.getLong("time_next_update_unix") * 1000, obtenido)
    }

    /** Toma la mediana de las compras y de las ventas de los exchanges con precio, para que uno raro no la mueva. */
    fun leerCripto(texto: String, obtenido: Long): Cripto = json {
        val raiz = JSONObject(texto)
        val precios = raiz.keys().asSequence().mapNotNull { raiz.optJSONObject(it) }
            .filter { it.optDouble("ask") > 0 && it.optDouble("bid") > 0 }
            .toList()
        val masNuevo = precios.maxOfOrNull { it.optLong("time") } ?: 0
        val vigentes = precios.filter { masNuevo - it.optLong("time") <= ANTIGUEDAD_MAXIMA_S }
        if (vigentes.isEmpty()) throw FuenteInvalida("CriptoYa: ningún exchange con precio")
        val fecha = if (masNuevo > 0) Instant.ofEpochSecond(masNuevo).toString() else ""
        val cotizacion = Cotizacion(mediana(vigentes.map { it.getDouble("bid") }), mediana(vigentes.map { it.getDouble("ask") }), fecha)
        Cripto(cotizacion, vigentes.size, obtenido)
    }

    internal fun mediana(valores: List<Double>): Double {
        val ordenados = valores.sorted()
        val medio = ordenados.size / 2
        return if (ordenados.size % 2 == 1) ordenados[medio] else (ordenados[medio - 1] + ordenados[medio]) / 2
    }

    private inline fun <T> json(lectura: () -> T): T = try {
        lectura()
    } catch (e: JSONException) {
        throw FuenteInvalida("JSON inesperado: ${e.message}")
    }

    /** Las cotizaciones de una lista de DolarApi, por el valor de [clave] ("casa" o "moneda"). */
    private fun porClave(lista: JSONArray, clave: String): Map<String, Cotizacion> {
        val resultado = HashMap<String, Cotizacion>(lista.length())
        for (i in 0 until lista.length()) {
            val item = lista.getJSONObject(i)
            resultado[item.getString(clave)] = cotizacion(item)
        }
        return resultado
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
