package ar.conversor.monedas

import android.os.Looper
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

/** La pantalla con una DolarApi falsa en un servidor local. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PantallaTest {

    private lateinit var servidor: HttpServer

    @Before
    fun levantarServidor() {
        servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        servidor.createContext("/v1/dolares") { responder(it, Muestras.DOLARES) }
        servidor.createContext("/v1/cotizaciones/brl") { responder(it, Muestras.REAL) }
        servidor.start()
        Fuente.base = "http://127.0.0.1:${servidor.address.port}/v1/"
    }

    @After
    fun bajarServidor() {
        servidor.stop(0)
        Fuente.base = Fuente.BASE_DOLARAPI
    }

    @Test
    fun alEscribirEnUnaMonedaCalculaLasOtras() {
        val pantalla = abrir()
        esperar { pantalla.texto(R.id.venta_dolar) == "$ 1.645,00" }
        assertTrue(pantalla.texto(R.id.estado).startsWith("Cotizaciones al día"))

        val pesos = pantalla.findViewById<EditText>(R.id.monto_ars)
        pesos.requestFocus()
        pesos.setText("1645")
        assertEquals("1,00", pantalla.texto(R.id.monto_usd))
        assertEquals("5,86", pantalla.texto(R.id.monto_brl))

        // Con otro dólar se recalcula desde los pesos escritos.
        pantalla.findViewById<RadioButton>(R.id.casa_blue).performClick()
        assertEquals("Dólar blue", pantalla.texto(R.id.nombre_dolar))
        assertEquals("0,99", pantalla.texto(R.id.monto_usd))
        assertEquals("1645", pantalla.texto(R.id.monto_ars))

        // Al pasar a dólares, el punto se toma como coma decimal y los pesos quedan con separador de miles.
        val dolares = pantalla.findViewById<EditText>(R.id.monto_usd)
        dolares.requestFocus()
        dolares.setText("100.5")
        assertEquals("100,5", pantalla.texto(R.id.monto_usd))
        assertEquals("166.830,00", pantalla.texto(R.id.monto_ars))
        assertEquals("594,44", pantalla.texto(R.id.monto_brl))

        // Borrar el monto vacía las otras.
        dolares.setText("")
        assertEquals("", pantalla.texto(R.id.monto_ars))
    }

    @Test
    fun sinConexionUsaLaUltimaCotizacionYLoAvisa() {
        val primera = abrir()
        esperar { primera.texto(R.id.venta_dolar) == "$ 1.645,00" }

        // Puerto cerrado: la conexión falla como sin internet.
        Fuente.base = "http://127.0.0.1:1/v1/"
        val pantalla = abrir()
        esperar { pantalla.texto(R.id.estado).startsWith("Sin conexión") }
        assertTrue(pantalla.texto(R.id.estado).contains("Se usa la última cotización"))
        assertEquals("$ 1.645,00", pantalla.texto(R.id.venta_dolar))

        pantalla.findViewById<EditText>(R.id.monto_usd).setText("2")
        assertEquals("3.290,00", pantalla.texto(R.id.monto_ars))
    }

    @Test
    fun sinConexionNiCotizacionGuardadaLoExplica() {
        Fuente.base = "http://127.0.0.1:1/v1/"
        val pantalla = abrir()
        esperar { pantalla.texto(R.id.estado).startsWith("Sin conexión y todavía") }
        assertEquals("Sin dato", pantalla.texto(R.id.venta_dolar))
        pantalla.findViewById<EditText>(R.id.monto_ars).setText("100")
        assertEquals("", pantalla.texto(R.id.monto_usd))
    }

    private fun abrir(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun MainActivity.texto(id: Int): String = findViewById<TextView>(id).text.toString()

    /** La descarga corre en otro hilo y vuelve por el hilo principal: se espera a que llegue. */
    private fun esperar(condicion: () -> Boolean) {
        val limite = System.currentTimeMillis() + 10_000
        while (!condicion()) {
            check(System.currentTimeMillis() < limite) { "No se cumplió la condición a tiempo" }
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun responder(intercambio: HttpExchange, cuerpo: String) {
        val bytes = cuerpo.toByteArray()
        intercambio.responseHeaders.add("Content-Type", "application/json")
        intercambio.sendResponseHeaders(200, bytes.size.toLong())
        intercambio.responseBody.use { it.write(bytes) }
    }
}
