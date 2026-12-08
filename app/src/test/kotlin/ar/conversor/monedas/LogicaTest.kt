package ar.conversor.monedas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun editableSinMilesNiCerosDeMas() {
        assertEquals("1660", Formato.editable(1660.0))
        assertEquals("1660,5", Formato.editable(1660.5))
        assertEquals("0,6", Formato.editable(0.6024))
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
        assertEquals("0,", Formato.normalizar(","))
        assertEquals("100", Formato.normalizar("1a0-0"))
        assertEquals("123456789012", Formato.normalizar("1234567890123"))
    }

    @Test
    fun fechasEnHoraLocal() {
        assertEquals("08/12 13:06", Formato.diaYHora("2026-12-08T16:06:00.000Z", buenosAires))
        assertEquals("", Formato.diaYHora("no es una fecha", buenosAires))
        assertEquals("13:06", Formato.hora(1_796_745_960_000, buenosAires))
    }
}

class ConversorTest {

    @Test
    fun convierteDesdeCadaMonedaPasandoPorPesos() {
        val desdePesos = Conversor.convertir(1660.0, Moneda.ARS, dolar = 1660.0, real = 280.0)
        assertEquals(1660.0, desdePesos.getValue(Moneda.ARS), 1e-9)
        assertEquals(1.0, desdePesos.getValue(Moneda.USD), 1e-9)
        assertEquals(1660.0 / 280.0, desdePesos.getValue(Moneda.BRL), 1e-9)

        val desdeDolares = Conversor.convertir(100.0, Moneda.USD, dolar = 1660.0, real = 280.0)
        assertEquals(166_000.0, desdeDolares.getValue(Moneda.ARS), 1e-9)

        val desdeReales = Conversor.convertir(10.0, Moneda.BRL, dolar = 1660.0, real = 280.0)
        assertEquals(2800.0, desdeReales.getValue(Moneda.ARS), 1e-9)
        assertEquals(2800.0 / 1660.0, desdeReales.getValue(Moneda.USD), 1e-9)
    }
}

class FuenteTest {

    @Test
    fun leeLasCotizacionesDeDolarApi() {
        val datos = Fuente.leer(Muestras.DOLARES, Muestras.REAL, 123L)
        assertEquals(1660.0, datos.dolares.getValue("blue").venta, 0.0)
        assertEquals(1612.5, datos.dolares.getValue("bolsa").compra, 0.0)
        assertEquals(2138.5, datos.dolares.getValue("tarjeta").venta, 0.0)
        assertEquals(280.6515, datos.real.venta, 0.0)
        assertEquals(123L, datos.obtenido)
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

    @Test(expected = FuenteInvalida::class)
    fun rechazaUnJsonQueNoEsElEsperado() {
        Fuente.leer("""{"error":"no"}""", Muestras.REAL, 0L)
    }

    @Test(expected = FuenteInvalida::class)
    fun rechazaUnaVentaEnCero() {
        Fuente.leer(Muestras.DOLARES, """{"casa":"oficial","compra":0,"venta":0}""", 0L)
    }
}
