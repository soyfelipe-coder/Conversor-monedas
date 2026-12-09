package ar.conversor.monedas

import java.io.IOException

/** Un problema al actualizar: de qué fuente, si fue por falta de conexión y de cuándo es la cotización guardada (si hay). */
class Problema(val fuente: String, val sinConexion: Boolean, val guardadaDel: Long?)

class Resultado(val cotizaciones: Cotizaciones, val problemas: List<Problema>)

/**
 * Descarga solo las cotizaciones que necesitan las monedas en pantalla y guarda las nuevas.
 * Corre fuera del hilo principal.
 */
class Actualizacion(private val almacen: Almacen) {

    fun ejecutar(monedas: List<Moneda>, actuales: Cotizaciones, ahora: Long): Resultado {
        val problemas = ArrayList<Problema>()
        val origenes = monedas.mapTo(HashSet()) { it.origen }

        // El dólar hace falta también para las monedas del resto del mundo.
        var argentina = actuales.argentina
        if (Origen.DOLAR in origenes || Origen.OFICIAL in origenes || Origen.MUNDO in origenes) {
            intentar(DOLARAPI, argentina?.obtenido, problemas) {
                val respuesta = Fuente.descargarArgentina()
                Fuente.leerArgentina(respuesta.dolares, respuesta.oficiales, ahora).also { almacen.guardarArgentina(respuesta, ahora) }
            }?.let { argentina = it }
        }

        // ExchangeRate-API actualiza una vez por día y avisa cuándo: hasta entonces no se vuelve a pedir.
        var mundo = actuales.mundo
        if (Origen.MUNDO in origenes && (mundo == null || ahora >= mundo.proxima)) {
            intentar(EXCHANGERATE, mundo?.obtenido, problemas) {
                val texto = Fuente.descargarMundo()
                Fuente.leerMundo(texto, ahora).also { almacen.guardarMundo(texto, ahora) }
            }?.let { mundo = it }
        }

        val criptos = HashMap(actuales.criptos)
        for (moneda in monedas) {
            if (moneda.origen != Origen.CRIPTO) continue
            intentar(CRIPTOYA, criptos[moneda.codigo]?.obtenido, problemas) {
                val texto = Fuente.descargarCripto(moneda.codigo)
                Fuente.leerCripto(texto, ahora).also { almacen.guardarCripto(moneda.codigo, texto, ahora) }
            }?.let { criptos[moneda.codigo] = it }
        }

        return Resultado(Cotizaciones(argentina, mundo, criptos), problemas)
    }

    private inline fun <T> intentar(fuente: String, guardadaDel: Long?, problemas: MutableList<Problema>, descarga: () -> T): T? =
        try {
            descarga()
        } catch (e: IOException) {
            problemas += Problema(fuente, sinConexion = true, guardadaDel = guardadaDel)
            null
        } catch (e: FuenteInvalida) {
            problemas += Problema(fuente, sinConexion = false, guardadaDel = guardadaDel)
            null
        }

    private companion object {
        // Los nombres con que se las menciona en la pantalla.
        const val DOLARAPI = "DolarApi"
        const val EXCHANGERATE = "ExchangeRate-API"
        const val CRIPTOYA = "CriptoYa"
    }
}
