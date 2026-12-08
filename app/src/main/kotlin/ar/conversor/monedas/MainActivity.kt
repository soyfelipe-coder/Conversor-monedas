package ar.conversor.monedas

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.Editable
import android.text.Selection
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private enum class Fallo { SIN_CONEXION, FUENTE }

    private lateinit var almacen: Almacen
    private lateinit var campos: Map<Moneda, EditText>
    private lateinit var filaEstado: View
    private lateinit var estado: TextView
    private lateinit var actualizar: TextView
    private lateinit var nombreDolar: TextView
    private lateinit var tituloCotizacion: TextView
    private lateinit var valorDolar: TextView
    private lateinit var detalleDolar: TextView
    private lateinit var valorReal: TextView
    private lateinit var detalleReal: TextView

    private val principal = Handler(Looper.getMainLooper())
    private val refresco = Runnable { descargar() }
    private var ejecutor: ExecutorService? = null

    private var datos: Datos? = null
    private var casa = ""
    private var valor = Valor.PROMEDIO
    private var fallo: Fallo? = null
    private var descargando = false

    /** Ya se obtuvo una cotización nueva desde que se abrió la app. */
    private var alDia = false
    private var visible = false

    /** El campo donde se escribió por última vez: los otros dos se calculan a partir de él. */
    private var origen = Moneda.ARS

    /** Evita que los cambios hechos por código se tomen como escritos por el usuario. */
    private var cambiandoTexto = false

    override fun onCreate(estadoGuardado: Bundle?) {
        super.onCreate(estadoGuardado)
        setContentView(R.layout.activity_main)
        dibujarDetrasDeLasBarras()

        almacen = Almacen(this)
        campos = mapOf(
            Moneda.ARS to findViewById(R.id.monto_ars),
            Moneda.BRL to findViewById(R.id.monto_brl),
            Moneda.USD to findViewById(R.id.monto_usd),
        )
        filaEstado = findViewById(R.id.fila_estado)
        estado = findViewById(R.id.estado)
        actualizar = findViewById(R.id.actualizar)
        nombreDolar = findViewById(R.id.nombre_dolar)
        tituloCotizacion = findViewById(R.id.titulo_cotizacion)
        valorDolar = findViewById(R.id.valor_dolar)
        detalleDolar = findViewById(R.id.detalle_dolar)
        valorReal = findViewById(R.id.valor_real)
        detalleReal = findViewById(R.id.detalle_real)

        prepararCampos()
        casa = elegir(R.id.selector_dolar, CASAS, almacen.casa) { casa = it; almacen.casa = it }
        valor = elegir(R.id.selector_valor, VALORES, almacen.valor) { valor = it; almacen.valor = it }
        actualizar.setOnClickListener { descargar() }
        prepararCierre()

        // La última cotización guardada se muestra al instante; la nueva llega en onStart.
        datos = almacen.cargar()
        mostrarCotizaciones()
        mostrarEstado()
    }

    override fun onStart() {
        super.onStart()
        visible = true
        descargar()
    }

    override fun onStop() {
        super.onStop()
        visible = false
        principal.removeCallbacks(refresco)
    }

    override fun onSaveInstanceState(estado: Bundle) {
        super.onSaveInstanceState(estado)
        estado.putString(ORIGEN, origen.name)
    }

    /** Si Android recrea la pantalla (por ejemplo, al pasar a modo oscuro), los campos vuelven sin recalcularse. */
    override fun onRestoreInstanceState(estado: Bundle) {
        cambiandoTexto = true
        super.onRestoreInstanceState(estado)
        cambiandoTexto = false
        estado.getString(ORIGEN)?.let { origen = Moneda.valueOf(it) }
        convertir()
    }

    override fun onDestroy() {
        super.onDestroy()
        principal.removeCallbacksAndMessages(null)
        ejecutor?.shutdownNow()
        // Al cerrar la app no queda nada en memoria: se termina el proceso.
        if (isFinishing && !isChangingConfigurations) Process.killProcess(Process.myPid())
    }

    // Solo se llama hasta Android 12L; desde Android 13 lo reemplaza el OnBackInvokedCallback de prepararCierre.
    @Deprecated("Desde Android 13 se usa OnBackInvokedCallback")
    @Suppress("DEPRECATION")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        cerrar()
    }

    // ---- Campos y conversión ----

    private fun prepararCampos() {
        val teclado = getSystemService(InputMethodManager::class.java)
        val tarjetas = mapOf(Moneda.ARS to R.id.tarjeta_ars, Moneda.BRL to R.id.tarjeta_brl, Moneda.USD to R.id.tarjeta_usd)
        for ((moneda, campo) in campos) {
            campo.addTextChangedListener(Escritura(moneda))
            campo.setOnFocusChangeListener { _, foco -> alCambiarFoco(campo, foco) }
            campo.setOnEditorActionListener { _, accion, _ ->
                if (accion != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
                teclado.hideSoftInputFromWindow(campo.windowToken, 0)
                campo.clearFocus()
                true
            }
            // Tocar cualquier parte de la tarjeta lleva al campo.
            findViewById<View>(tarjetas.getValue(moneda)).setOnClickListener {
                campo.requestFocus()
                teclado.showSoftInput(campo, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    /** Con el foco, el monto queda sin separador de miles para editarlo; sin el foco, con separador. */
    private fun alCambiarFoco(campo: EditText, foco: Boolean) {
        val valor = Formato.leer(campo.text.toString()) ?: return
        ponerTexto(campo, if (foco) Formato.editable(valor) else Formato.mostrar(valor))
        if (foco) campo.selectAll()
    }

    private inner class Escritura(private val moneda: Moneda) : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, inicio: Int, cuenta: Int, despues: Int) = Unit
        override fun onTextChanged(s: CharSequence, inicio: Int, antes: Int, cuenta: Int) = Unit

        override fun afterTextChanged(texto: Editable) {
            if (cambiandoTexto) return
            val escrito = texto.toString()
            val limpio = Formato.normalizar(escrito)
            if (limpio != escrito) {
                // Se corrige en el lugar, sin setText, para que el teclado no se reinicie.
                val cursor = Selection.getSelectionEnd(texto) + limpio.length - escrito.length
                cambiandoTexto = true
                texto.replace(0, texto.length, limpio)
                cambiandoTexto = false
                Selection.setSelection(texto, cursor.coerceIn(0, limpio.length))
            }
            origen = moneda
            convertir()
        }
    }

    /** Calcula los otros dos campos a partir del que se escribió, con el dólar elegido, el real oficial y el valor elegido. */
    private fun convertir() {
        val dolar = datos?.dolares?.get(casa)?.valor(valor)
        val real = datos?.real?.valor(valor)
        val monto = Formato.leer(campos.getValue(origen).text.toString())
        val resultado = if (monto == null || dolar == null || real == null) null
        else Conversor.convertir(monto, origen, dolar, real)
        for ((moneda, campo) in campos) {
            if (moneda == origen) continue
            val valor = resultado?.get(moneda)
            ponerTexto(campo, when {
                valor == null -> ""
                campo.hasFocus() -> Formato.editable(valor)
                else -> Formato.mostrar(valor)
            })
        }
    }

    private fun ponerTexto(campo: EditText, texto: String) {
        if (campo.text.toString() == texto) return
        cambiandoTexto = true
        campo.setText(texto)
        cambiandoTexto = false
    }

    // ---- Tipo de dólar y valor ----

    /**
     * Marca en el selector [grupo] la opción [guardada] (o la primera, si ya no existe) y devuelve la marcada.
     * Cada cambio llama a [alCambiar] y vuelve a mostrar las cotizaciones y la conversión.
     */
    private fun <T> elegir(grupo: Int, opciones: Map<Int, T>, guardada: T, alCambiar: (T) -> Unit): T {
        val selector = findViewById<RadioGroup>(grupo)
        val marcada = opciones.entries.firstOrNull { it.value == guardada } ?: opciones.entries.first()
        selector.check(marcada.key)
        selector.setOnCheckedChangeListener { _, id ->
            val opcion = opciones[id] ?: return@setOnCheckedChangeListener
            alCambiar(opcion)
            mostrarCotizaciones()
        }
        return marcada.value
    }

    // ---- Cotizaciones ----

    private fun descargar() {
        principal.removeCallbacks(refresco)
        if (descargando) return
        descargando = true
        mostrarEstado()
        val hilo = ejecutor ?: Executors.newSingleThreadExecutor().also { ejecutor = it }
        hilo.execute {
            val (nuevos, error) = try {
                val respuesta = Fuente.descargar()
                val ahora = System.currentTimeMillis()
                val leidos = Fuente.leer(respuesta.dolares, respuesta.real, ahora)
                almacen.guardar(respuesta, ahora)
                Pair(leidos, null)
            } catch (e: IOException) {
                Pair(null, Fallo.SIN_CONEXION)
            } catch (e: FuenteInvalida) {
                Pair(null, Fallo.FUENTE)
            }
            principal.post { terminarDescarga(nuevos, error) }
        }
    }

    private fun terminarDescarga(nuevos: Datos?, error: Fallo?) {
        if (isDestroyed) return
        descargando = false
        fallo = error
        if (nuevos != null) {
            datos = nuevos
            alDia = true
        }
        mostrarCotizaciones()
        mostrarEstado()
        if (visible) principal.postDelayed(refresco, INTERVALO_MS)
    }

    private fun mostrarCotizaciones() {
        val dolar = datos?.dolares?.get(casa)
        val real = datos?.real
        tituloCotizacion.text = getString(R.string.cotizacion_titulo, getString(NOMBRES_VALORES.getValue(valor)))
        nombreDolar.text = getString(R.string.dolar_casa, getString(NOMBRES_CASAS.getValue(casa)))
        valorDolar.text = dolar?.valor(valor)?.let { Formato.pesos(it) } ?: getString(R.string.sin_dato)
        detalleDolar.text = dolar?.let { detalle(it) } ?: ""
        valorReal.text = real?.valor(valor)?.let { Formato.pesos(it) } ?: getString(R.string.sin_dato)
        detalleReal.text = real?.let { detalle(it) } ?: ""
        convertir()
    }

    private fun detalle(cotizacion: Cotizacion): String {
        val compra = cotizacion.compraValida?.let { Formato.pesos(it) } ?: getString(R.string.sin_dato)
        return getString(R.string.detalle_cotizacion, compra, Formato.pesos(cotizacion.venta), Formato.diaYHora(cotizacion.fecha))
    }

    private fun mostrarEstado() {
        val ultimos = datos
        val error = fallo
        actualizar.isEnabled = !descargando
        actualizar.setText(if (descargando) R.string.actualizando else R.string.actualizar)
        estado.text = when {
            error == Fallo.SIN_CONEXION && ultimos != null -> getString(R.string.estado_sin_conexion, Formato.diaYHora(ultimos.obtenido))
            error == Fallo.FUENTE && ultimos != null -> getString(R.string.estado_fuente, Formato.diaYHora(ultimos.obtenido))
            error == Fallo.SIN_CONEXION -> getString(R.string.estado_sin_conexion_sin_datos)
            error == Fallo.FUENTE -> getString(R.string.estado_fuente_sin_datos)
            ultimos == null -> getString(R.string.estado_buscando)
            alDia -> getString(R.string.estado_al_dia, Formato.hora(ultimos.obtenido))
            // Al abrir, hasta que llega la nueva, se ve cuándo se obtuvo la guardada.
            else -> getString(R.string.estado_guardada, Formato.diaYHora(ultimos.obtenido))
        }
        filaEstado.setBackgroundResource(if (error != null) R.drawable.estado_aviso else R.drawable.estado_normal)
        estado.setTextColor(getColor(if (error != null) R.color.aviso_texto else R.color.texto_secundario))
    }

    // ---- Ventana y cierre ----

    /** La app dibuja detrás de las barras del sistema y deja lugar para ellas y para el teclado. */
    private fun dibujarDetrasDeLasBarras() {
        val raiz = findViewById<View>(R.id.raiz)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            raiz.setOnApplyWindowInsetsListener { vista, insets ->
                val m = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                vista.setPadding(m.left, m.top, m.right, m.bottom)
                WindowInsets.CONSUMED
            }
        } else {
            @Suppress("DEPRECATION")
            run {
                val oscuro = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    (if (oscuro) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                raiz.setOnApplyWindowInsetsListener { vista, insets ->
                    vista.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                    insets.consumeSystemWindowInsets()
                }
            }
        }
    }

    /** Atrás cierra la app del todo (sin esto, desde Android 12 queda abierta en segundo plano). */
    private fun prepararCierre() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { cerrar() }
        }
    }

    private fun cerrar() {
        finishAndRemoveTask()
    }

    private companion object {
        /** Cada cuánto se actualizan las cotizaciones mientras la app está a la vista. */
        const val INTERVALO_MS = 60_000L
        const val ORIGEN = "origen"

        /** Las casas de DolarApi que se pueden elegir. */
        val CASAS = mapOf(
            R.id.casa_oficial to "oficial",
            R.id.casa_blue to "blue",
            R.id.casa_mep to "bolsa",
            R.id.casa_tarjeta to "tarjeta",
        )
        val NOMBRES_CASAS = mapOf(
            "oficial" to R.string.casa_oficial,
            "blue" to R.string.casa_blue,
            "bolsa" to R.string.casa_mep,
            "tarjeta" to R.string.casa_tarjeta,
        )

        /** Qué valor de cada cotización se usa para convertir. */
        val VALORES = mapOf(
            R.id.valor_promedio to Valor.PROMEDIO,
            R.id.valor_compra to Valor.COMPRA,
            R.id.valor_venta to Valor.VENTA,
        )
        val NOMBRES_VALORES = mapOf(
            Valor.PROMEDIO to R.string.valor_promedio,
            Valor.COMPRA to R.string.valor_compra,
            Valor.VENTA to R.string.valor_venta,
        )
    }
}
