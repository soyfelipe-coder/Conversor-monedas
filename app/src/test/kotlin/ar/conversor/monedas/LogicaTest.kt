package ar.conversor.monedas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class FormatoTest {

    private val buenosAires = ZoneId.of("America/Argentina/Buenos_Aires")

    @Test
    fun muestraConSeparadorDeMilesYDosDecimales() {
        assertEquals("1.660,00", Formato.mostrar(1660.0))
        assertEquals("0,60", Formato.mostrar(0.6024))
        assertEquals("1.234.567,89", Formato.mostrar(1234567.885))
        assertEquals("$ 280,65", Formato.pesos(280.6515))
    }

    @Test
    fun muestraLosDecimalesDeLaMonedaYMasSiElValorEsChico() {
        assertEquals("0,00001962", Formato.mostrar(0.000019624470018, 8))
        assertEquals("1,50", Formato.mostrar(1.5, 8))
        // Menor que 1: al menos dos cifras, aunque la moneda use dos decimales.
        assertEquals("0,061", Formato.mostrar(0.0612))
        assertEquals("$ 0,000039", Formato.pesos(0.0000391))
    }

    @Test
    fun editableSinMilesNiCerosDeMas() {
        assertEquals("1660", Formato.editable(1660.0))
        assertEquals("1660,5", Formato.editable(1660.5))
        assertEquals("0,6", Formato.editable(0.6024))
        assertEquals("0,00001962", Formato.editable(0.000019624470018, 8))
    }

    @Test
    fun leeConYSinSeparadorDeMiles() {
        assertEquals(1660.5, Formato.leer("1.660,50")!!, 0.0)
        assertEquals(1660.5, Formato.leer("1660,5")!!, 0.0)
        assertEquals(0.0, Formato.leer("0,")!!, 0.0)
        assertNull(Formato.leer(""))
    }

    @Test
    fun normalizaLoQueSeEscribe() {
        assertEquals("12,5", Formato.normalizar("12.5"))
        assertEquals("12,5", Formato.normalizar("12,5,"))
        assertEquals("12,55", Formato.normalizar("12,555"))
        assertEquals("0,00012345", Formato.normalizar("0.000123456", 8))
        assertEquals("0,", Formato.normalizar(","))
        assertEquals("100", Formato.normalizar("1a0-0"))
        assertEquals("123456789012345", Formato.normalizar("1234567890123456"))
    }

    @Test
    fun fechasEnHoraLocal() {
        assertEquals("08/12 13:06", Formato.diaYHora("2026-12-08T16:06:00.000Z", buenosAires))
        assertEquals("", Formato.diaYHora("no es una fecha", buenosAires))
        assertEquals("13:06", Formato.hora(1_796_745_960_000, buenosAires))
    }
}

class CatalogoTest {

    @Test
    fun cadaMonedaApareceUnaSolaVez() {
        val codigos = Catalogo.TODAS.map { it.codigo }
        assertEquals(codigos.size, codigos.toSet().size)
        assertEquals(147, Catalogo.MUNDO.size)
        assertTrue(Catalogo.MUNDO.all { it.codigo.length == 3 })
    }

    @Test
    fun porDefectoPesosRealesYDolares() {
        assertEquals(listOf("ARS", "BRL", "USD"), Catalogo.POR_DEFECTO.map { it.codigo })
        assertEquals(Origen.CRIPTO, Catalogo.buscar("BTC")?.origen)
        assertNull(Catalogo.buscar("XYZ"))
    }
}

class CotizacionesTest {

    private val cotizaciones = Cotizaciones(
        Fuente.leerArgentina(Muestras.DOLARES, Muestras.OFICIALES, 1L),
        Fuente.leerMundo(Muestras.MUNDO, 2L),
        mapOf("BTC" to Fuente.leerCripto(Muestras.CRIPTO_BTC, 3L)),
    )

    private fun pesosPor(codigo: String, casa: String = "oficial", valor: Valor = Valor.PROMEDIO) =
        cotizaciones.pesosPor(Catalogo.buscar(codigo)!!, casa, valor)!!

    @Test
    fun cuantosPesosValeCadaMoneda() {
        assertEquals(1.0, pesosPor("ARS"), 0.0)
        assertEquals(1620.0, pesosPor("USD"), 1e-9)
        assertEquals(1650.0, pesosPor("USD", casa = "blue"), 1e-9)
        assertEquals(1750.43265, pesosPor("EUR"), 1e-9)
        assertEquals(1757.3261, pesosPor("EUR", valor = Valor.VENTA), 1e-9)
        assertEquals(82_550_000.0, pesosPor("BTC"), 1e-6)
        // Las del resto del mundo pasan por el dólar elegido.
        assertEquals(1620.0 / 19.880888, pesosPor("MXN"), 1e-9)
        assertEquals(1650.0 / 19.880888, pesosPor("MXN", casa = "blue"), 1e-9)
    }

    @Test
    fun convierteEntreDosMonedasPasandoPorPesos() {
        val euro = Catalogo.buscar("EUR")!!
        val bitcoin = Catalogo.buscar("BTC")!!
        assertEquals(82_550_000.0 / 1750.43265, cotizaciones.convertir(1.0, bitcoin, euro, "oficial", Valor.PROMEDIO)!!, 1e-6)
    }

    @Test
    fun sinCotizacionNoHayConversion() {
        val vacias = Cotizaciones()
        assertNull(vacias.pesosPor(Catalogo.buscar("MXN")!!, "oficial", Valor.PROMEDIO))
        assertNull(cotizaciones.pesosPor(Catalogo.buscar("ETH")!!, "oficial", Valor.PROMEDIO))
        assertNull(cotizaciones.convertir(1.0, Catalogo.PESO, Catalogo.buscar("ETH")!!, "oficial", Valor.PROMEDIO))
        assertEquals(3L, cotizaciones.ultimaObtenida())
    }

    @Test
    fun elValorDeUnaCotizacionEsElPromedioLaCompraOLaVenta() {
        val cotizacion = Cotizacion(compra = 1595.0, venta = 1645.0, fecha = "")
        assertEquals(1620.0, cotizacion.valor(Valor.PROMEDIO)!!, 0.0)
        assertEquals(1595.0, cotizacion.valor(Valor.COMPRA)!!, 0.0)
        assertEquals(1645.0, cotizacion.valor(Valor.VENTA)!!, 0.0)

        // Sin compra informada no hay promedio ni compra: no se inventa un valor.
        val sinCompra = Cotizacion(compra = Double.NaN, venta = 1645.0, fecha = "")
        assertNull(sinCompra.valor(Valor.PROMEDIO))
        assertNull(sinCompra.valor(Valor.COMPRA))
        assertEquals(1645.0, sinCompra.valor(Valor.VENTA)!!, 0.0)
    }
}

class FuenteTest {

    @Test
    fun leeDolarApi() {
        val argentina = Fuente.leerArgentina(Muestras.DOLARES, Muestras.OFICIALES, 123L)
        assertEquals(1660.0, argentina.dolares.getValue("blue").venta, 0.0)
        assertEquals(1612.5, argentina.dolares.getValue("bolsa").compra, 0.0)
        assertEquals(280.6515, argentina.oficiales.getValue("BRL").venta, 0.0)
        assertEquals(39.2848, argentina.oficiales.getValue("UYU").compra, 0.0)
        assertEquals(123L, argentina.obtenido)
    }

    @Test
    fun leeExchangeRateApi() {
        val mundo = Fuente.leerMundo(Muestras.MUNDO, 5L)
        assertEquals(19.880888, mundo.porDolar.getValue("MXN"), 0.0)
        assertEquals(1_796_774_552_000L, mundo.actualizado)
        assertEquals(4_102_444_800_000L, mundo.proxima)
    }

    @Test
    fun leeCriptoYaConLaMedianaDeLosExchangesVigentes() {
        val cripto = Fuente.leerCripto(Muestras.CRIPTO_BTC, 7L)
        assertEquals(3, cripto.exchanges)
        assertEquals(81_000_000.0, cripto.cotizacion.compra, 0.0)
        assertEquals(84_100_000.0, cripto.cotizacion.venta, 0.0)
        assertEquals("2026-12-09T02:40:20Z", cripto.cotizacion.fecha)
    }

    @Test
    fun laMedianaConCantidadParEsElPromedioDeLasDelMedio() {
        assertEquals(2.5, Fuente.mediana(listOf(4.0, 1.0, 2.0, 3.0)), 0.0)
        assertEquals(2.0, Fuente.mediana(listOf(3.0, 1.0, 2.0)), 0.0)
    }

    @Test(expected = FuenteInvalida::class)
    fun rechazaUnJsonQueNoEsElEsperado() {
        Fuente.leerArgentina("""{"error":"no"}""", Muestras.OFICIALES, 0L)
    }

    @Test(expected = FuenteInvalida::class)
    fun rechazaUnaVentaEnCero() {
        Fuente.leerArgentina(Muestras.DOLARES, """[{"moneda":"EUR","compra":0,"venta":0}]""", 0L)
    }

    @Test(expected = FuenteInvalida::class)
    fun rechazaUnErrorDeExchangeRateApi() {
        Fuente.leerMundo("""{"result":"error","error-type":"unsupported-code"}""", 0L)
    }

    @Test(expected = FuenteInvalida::class)
    fun rechazaCriptoSinPrecios() {
        Fuente.leerCripto("""{"ripio":{"ask":0,"bid":0,"time":1}}""", 0L)
    }
}
