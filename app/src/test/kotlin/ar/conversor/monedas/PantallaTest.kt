package ar.conversor.monedas

import android.app.Dialog
import android.os.Looper
import android.text.Spanned
import android.text.style.URLSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ListView
import android.widget.RadioButton
import android.widget.TextView
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** La pantalla con las tres fuentes falsas en un servidor local. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PantallaTest {

    private lateinit var servidor: HttpServer

    /** Cuántas veces se pidió cada dirección. */
    private val pedidos = ConcurrentHashMap<String, AtomicInteger>()

    @Before
    fun levantarServidor() {
        servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        servir("/v1/dolares", Muestras.DOLARES)
        servir("/v1/cotizaciones", Muestras.OFICIALES)
        servir("/v6/latest/USD", Muestras.MUNDO)
        servir("/api/btc/ars/1", Muestras.CRIPTO_BTC)
        servidor.start()
        apuntarA("http://127.0.0.1:${servidor.address.port}")
    }

    @After
    fun bajarServidor() {
        servidor.stop(0)
        Fuente.baseDolarApi = Fuente.DOLARAPI
        Fuente.baseMundo = Fuente.EXCHANGERATE
        Fuente.baseCripto = Fuente.CRIPTOYA
    }

    @Test
    fun alEscribirEnUnaMonedaCalculaLasOtrasConElPromedio() {
        val pantalla = abrir()
        // Dólar oficial: compra 1595 y venta 1645, promedio 1620. Real: promedio 280,5795.
        esperar { pantalla.valor("USD") == "$ 1.620,00" }
        assertEquals(listOf("ARS", "BRL", "USD"), pantalla.monedas())
        assertTrue(pantalla.texto(R.id.estado).startsWith("Cotizaciones al día"))
        assertEquals("Cotización (promedio)", pantalla.texto(R.id.titulo_cotizacion))
        assertEquals("$ 280,58", pantalla.valor("BRL"))

        val pesos = pantalla.monto("ARS")
        pesos.requestFocus()
        pesos.setText("1620")
        assertEquals("1,00", pantalla.monto("USD").text.toString())
        assertEquals("5,77", pantalla.monto("BRL").text.toString())

        // Con otro dólar se recalcula desde los pesos escritos.
        pantalla.findViewById<RadioButton>(R.id.casa_blue).performClick()
        assertEquals("Dólar blue", pantalla.tarjeta("USD").findViewById<TextView>(R.id.nombre).text.toString())
        assertEquals("0,98", pantalla.monto("USD").text.toString())
        assertEquals("1620", pesos.text.toString())

        // Al pasar a dólares, el punto se toma como coma decimal y los pesos quedan con separador de miles.
        val dolares = pantalla.monto("USD")
        dolares.requestFocus()
        dolares.setText("100.5")
        assertEquals("100,5", dolares.text.toString())
        assertEquals("165.825,00", pesos.text.toString())
        assertEquals("591,01", pantalla.monto("BRL").text.toString())

        // Borrar el monto vacía las otras.
        dolares.setText("")
        assertEquals("", pesos.text.toString())
    }

    @Test
    fun elValorSePuedeCambiarAVentaOCompraYSeRecuerda() {
        val pantalla = abrir()
        esperar { pantalla.valor("USD") == "$ 1.620,00" }
        pantalla.monto("ARS").setText("1620")

        pantalla.findViewById<RadioButton>(R.id.valor_venta).performClick()
        assertEquals("Cotización (venta)", pantalla.texto(R.id.titulo_cotizacion))
        assertEquals("$ 1.645,00", pantalla.valor("USD"))
        assertEquals("0,98", pantalla.monto("USD").text.toString())
        assertEquals("5,77", pantalla.monto("BRL").text.toString())

        pantalla.findViewById<RadioButton>(R.id.valor_compra).performClick()
        assertEquals("$ 1.595,00", pantalla.valor("USD"))
        assertEquals("1,02", pantalla.monto("USD").text.toString())
        assertEquals("5,78", pantalla.monto("BRL").text.toString())
        // La fecha del final depende de la zona horaria del equipo: no se compara.
        assertTrue(pantalla.detalle("USD").startsWith("Compra $ 1.595,00 · Venta $ 1.645,00 · "))

        // La próxima vez que se abre, sigue con compra.
        val otra = abrir()
        assertTrue(otra.findViewById<RadioButton>(R.id.valor_compra).isChecked)
        assertEquals("Cotización (compra)", otra.texto(R.id.titulo_cotizacion))
    }

    @Test
    fun sinConexionUsaLaUltimaCotizacionYLoAvisa() {
        val primera = abrir()
        esperar { primera.valor("USD") == "$ 1.620,00" }

        // Puerto cerrado: la conexión falla como sin internet.
        apuntarA("http://127.0.0.1:1")
        val pantalla = abrir()
        esperar { pantalla.texto(R.id.estado).startsWith("Sin conexión") }
        assertTrue(pantalla.texto(R.id.estado).contains("Se usa la última cotización"))
        assertEquals("$ 1.620,00", pantalla.valor("USD"))

        pantalla.monto("USD").setText("2")
        assertEquals("3.240,00", pantalla.monto("ARS").text.toString())
    }

    @Test
    fun sinConexionNiCotizacionGuardadaLoExplica() {
        apuntarA("http://127.0.0.1:1")
        val pantalla = abrir()
        esperar { pantalla.texto(R.id.estado).startsWith("Sin conexión y todavía") }
        assertEquals("Sin dato", pantalla.valor("USD"))
        pantalla.monto("ARS").setText("100")
        assertEquals("", pantalla.monto("USD").text.toString())
    }

    @Test
    fun seAgreganYSeQuitanMonedasDeDosACinco() {
        val pantalla = abrir()
        esperar { pantalla.valor("USD") == "$ 1.620,00" }
        assertTrue(pantalla.visible(R.id.agregar))
        assertTrue(pantalla.quitar("BRL").visibility == View.VISIBLE)

        // Con dos monedas ya no se puede quitar ninguna.
        pantalla.quitar("BRL").performClick()
        assertEquals(listOf("ARS", "USD"), pantalla.monedas())
        assertFalse(pantalla.quitar("ARS").visibility == View.VISIBLE)
        assertFalse(pantalla.quitar("USD").visibility == View.VISIBLE)
        assertNull(pantalla.filas().find { it == "fila_BRL" })

        pantalla.monto("ARS").setText("1620")
        pantalla.agregar("euro", "EUR")
        pantalla.agregar("mexi", "MXN")
        pantalla.agregar("bitc", "BTC")
        assertEquals(listOf("ARS", "USD", "EUR", "MXN", "BTC"), pantalla.monedas())

        // Con cinco, no se pueden agregar más.
        assertFalse(pantalla.visible(R.id.agregar))
        assertTrue(pantalla.quitar("EUR").visibility == View.VISIBLE)

        // Euro oficial de DolarApi, peso mexicano con el dólar oficial y bitcoin con la mediana de CriptoYa.
        esperar { pantalla.monto("BTC").text.toString() == "0,00001962" }
        assertEquals("0,93", pantalla.monto("EUR").text.toString())
        assertEquals("19,88", pantalla.monto("MXN").text.toString())
        assertEquals("$ 1.750,43", pantalla.valor("EUR"))
        assertEquals("$ 82.550.000,00", pantalla.valor("BTC"))
        assertTrue(pantalla.detalle("MXN").startsWith("1 US$ = 19,88 MXN · con el dólar oficial · "))
        assertTrue(pantalla.detalle("BTC").startsWith("Compra $ 81.000.000,00 · Venta $ 84.100.000,00 · mediana de 3 exchanges · "))
        assertTrue(pantalla.texto(R.id.estado).startsWith("Cotizaciones al día"))

        // Se escribe en bitcoin con hasta ocho decimales.
        val bitcoin = pantalla.monto("BTC")
        bitcoin.requestFocus()
        bitcoin.setText("0.000123456")
        assertEquals("0,00012345", bitcoin.text.toString())

        // Al volver a abrir, están las mismas monedas en el mismo orden.
        val otra = abrir()
        assertEquals(listOf("ARS", "USD", "EUR", "MXN", "BTC"), otra.monedas())
        assertEquals("$ 82.550.000,00", otra.valor("BTC"))
    }

    @Test
    fun laListaParaAgregarNoMuestraLasQueYaEstan() {
        val pantalla = abrir()
        pantalla.findViewById<View>(R.id.agregar).performClick()
        val lista = dialogo().findViewById<ListView>(R.id.lista)
        val codigos = (0 until lista.adapter.count).mapNotNull { (lista.adapter.getItem(it) as Moneda?)?.codigo }
        assertEquals(Catalogo.TODAS.size - 3, codigos.size)
        assertFalse("USD" in codigos)
        assertTrue("EUR" in codigos && "BTC" in codigos && "JPY" in codigos)

        // El buscador no distingue tildes y busca también por código.
        dialogo().findViewById<EditText>(R.id.buscador).setText("yen")
        assertTrue(lista.adapter.count >= 2)
        assertEquals("JPY", (0 until lista.adapter.count).firstNotNullOf { (lista.adapter.getItem(it) as Moneda?)?.codigo })
        dialogo().findViewById<EditText>(R.id.buscador).setText("cop")
        assertTrue((0 until lista.adapter.count).any { (lista.adapter.getItem(it) as Moneda?)?.codigo == "COP" })
    }

    @Test
    fun soloSePideLoQueHaceFalta() {
        val pantalla = abrir()
        esperar { pantalla.valor("USD") == "$ 1.620,00" }
        // Sin monedas del resto del mundo ni cripto, no se pide a ExchangeRate-API ni a CriptoYa.
        assertEquals(0, pedidos("/v6/latest/USD"))
        assertEquals(0, pedidos("/api/btc/ars/1"))

        pantalla.agregar("mexi", "MXN")
        esperar { pantalla.valor("MXN") != "Sin dato" }
        assertEquals(1, pedidos("/v6/latest/USD"))

        // ExchangeRate-API avisa cuándo actualiza: hasta entonces se usa lo guardado.
        val otra = abrir()
        esperar { otra.texto(R.id.estado).startsWith("Cotizaciones al día") }
        assertEquals("$ 81,49", otra.valor("MXN"))
        assertEquals(1, pedidos("/v6/latest/USD"))
    }

    @Test
    fun laNotaEnlazaAExchangeRateApi() {
        val nota = abrir().findViewById<TextView>(R.id.nota)
        assertTrue(nota.text.toString().endsWith("resto del mundo: Rates By Exchange Rate API."))
        val enlaces = (nota.text as Spanned).getSpans(0, nota.text.length, URLSpan::class.java)
        assertEquals(listOf("https://www.exchangerate-api.com"), enlaces.map { it.url })
    }

    @Test
    fun elSelectorDelDolarSoloApareceSiSeUsa() {
        val pantalla = abrir()
        assertTrue(pantalla.visible(R.id.selector_dolar))
        pantalla.quitar("USD").performClick()
        assertFalse(pantalla.visible(R.id.selector_dolar))
        assertFalse(pantalla.visible(R.id.etiqueta_dolar))

        // Las monedas del resto del mundo se calculan con el dólar elegido.
        pantalla.agregar("mexi", "MXN")
        assertTrue(pantalla.visible(R.id.selector_dolar))
    }

    // ---- Ayudas ----

    private fun abrir(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun MainActivity.texto(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun MainActivity.visible(id: Int): Boolean = findViewById<View>(id).visibility == View.VISIBLE

    private fun MainActivity.monto(codigo: String): EditText = window.decorView.findViewWithTag("monto_$codigo")

    private fun MainActivity.quitar(codigo: String): View = window.decorView.findViewWithTag("quitar_$codigo")

    /** La tarjeta que tiene el monto de [codigo]. */
    private fun MainActivity.tarjeta(codigo: String): View = monto(codigo).parent as View

    /** Los códigos de las monedas en pantalla, en orden. */
    private fun MainActivity.monedas(): List<String> {
        val contenedor = findViewById<ViewGroup>(R.id.contenedor_monedas)
        return (0 until contenedor.childCount).map { contenedor.getChildAt(it).findViewById<TextView>(R.id.codigo).text.toString() }
    }

    private fun MainActivity.filas(): List<String> {
        val filas = findViewById<ViewGroup>(R.id.filas_cotizacion)
        return (0 until filas.childCount).map { filas.getChildAt(it).tag as String }
    }

    private fun MainActivity.fila(codigo: String): View = findViewById<ViewGroup>(R.id.filas_cotizacion).findViewWithTag("fila_$codigo")

    private fun MainActivity.valor(codigo: String): String = fila(codigo).findViewById<TextView>(R.id.fila_valor).text.toString()

    private fun MainActivity.detalle(codigo: String): String = fila(codigo).findViewById<TextView>(R.id.fila_detalle).text.toString()

    /** Toca Agregar, busca [busqueda] y elige la moneda [codigo] de la lista. */
    private fun MainActivity.agregar(busqueda: String, codigo: String) {
        findViewById<View>(R.id.agregar).performClick()
        val dialogo = dialogo()
        dialogo.findViewById<EditText>(R.id.buscador).setText(busqueda)
        val lista = dialogo.findViewById<ListView>(R.id.lista)
        val posicion = (0 until lista.adapter.count).first { (lista.adapter.getItem(it) as Moneda?)?.codigo == codigo }
        lista.performItemClick(null, posicion, posicion.toLong())
        assertFalse(dialogo.isShowing)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun dialogo(): Dialog = ShadowDialog.getLatestDialog()

    /** La descarga corre en otro hilo y vuelve por el hilo principal: se espera a que llegue. */
    private fun esperar(condicion: () -> Boolean) {
        val limite = System.currentTimeMillis() + 10_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condicion()) return
            check(System.currentTimeMillis() < limite) { "No se cumplió la condición a tiempo" }
            Thread.sleep(20)
        }
    }

    private fun apuntarA(servidor: String) {
        Fuente.baseDolarApi = "$servidor/v1/"
        Fuente.baseMundo = "$servidor/v6/"
        Fuente.baseCripto = "$servidor/api/"
    }

    private fun pedidos(ruta: String): Int = pedidos[ruta]?.get() ?: 0

    private fun servir(ruta: String, cuerpo: String) {
        servidor.createContext(ruta) { intercambio ->
            pedidos.getOrPut(ruta) { AtomicInteger() }.incrementAndGet()
            responder(intercambio, cuerpo)
        }
    }

    private fun responder(intercambio: HttpExchange, cuerpo: String) {
        val bytes = cuerpo.toByteArray()
        intercambio.responseHeaders.add("Content-Type", "application/json")
        intercambio.sendResponseHeaders(200, bytes.size.toLong())
        intercambio.responseBody.use { it.write(bytes) }
    }
}
