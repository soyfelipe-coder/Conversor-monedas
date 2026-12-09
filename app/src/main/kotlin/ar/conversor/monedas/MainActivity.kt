package ar.conversor.monedas

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.Editable
import android.text.Html
import android.text.Selection
import android.text.TextWatcher
import android.text.method.LinkMovementMethod
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RadioGroup
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    /** Las vistas de la tarjeta de una moneda en pantalla. */
    private class Tarjeta(val moneda: Moneda, val vista: View, val nombre: TextView, val monto: EditText, val quitar: View)

    private lateinit var almacen: Almacen
    private lateinit var actualizacion: Actualizacion
    private lateinit var nombres: Nombres
    private lateinit var teclado: InputMethodManager
    private lateinit var contenedorMonedas: LinearLayout
    private lateinit var agregar: View
    private lateinit var etiquetaDolar: View
    private lateinit var selectorDolar: View
    private lateinit var filaEstado: View
    private lateinit var estado: TextView
    private lateinit var actualizar: TextView
    private lateinit var tituloCotizacion: TextView
    private lateinit var filasCotizacion: LinearLayout

    private val principal = Handler(Looper.getMainLooper())
    private val refresco = Runnable { descargar() }
    private var ejecutor: ExecutorService? = null

    /** Las monedas en pantalla, en orden, por código. */
    private val tarjetas = LinkedHashMap<String, Tarjeta>()
    private var cotizaciones = Cotizaciones()
    private var casa = ""
    private var valor = Valor.PROMEDIO
    private var problemas: List<Problema> = emptyList()
    private var descargando = false

    /** Se agregó una moneda mientras se descargaba: al terminar, se vuelve a descargar. */
    private var pendiente = false

    /** Cuándo fue la última actualización sin problemas desde que se abrió la app (0 si todavía no hubo). */
    private var alDia = 0L
    private var visible = false

    /** El código de la moneda donde se escribió por última vez: las otras se calculan a partir de ella. */
    private var origen = ""

    /** Evita que los cambios hechos por código se tomen como escritos por el usuario. */
    private var cambiandoTexto = false

    override fun onCreate(estadoGuardado: Bundle?) {
        super.onCreate(estadoGuardado)
        setContentView(R.layout.activity_main)
        dibujarDetrasDeLasBarras()

        almacen = Almacen(this)
        actualizacion = Actualizacion(almacen)
        nombres = Nombres(this)
        teclado = getSystemService(InputMethodManager::class.java)
        contenedorMonedas = findViewById(R.id.contenedor_monedas)
        agregar = findViewById(R.id.agregar)
        etiquetaDolar = findViewById(R.id.etiqueta_dolar)
        selectorDolar = findViewById(R.id.selector_dolar)
        filaEstado = findViewById(R.id.fila_estado)
        estado = findViewById(R.id.estado)
        actualizar = findViewById(R.id.actualizar)
        tituloCotizacion = findViewById(R.id.titulo_cotizacion)
        filasCotizacion = findViewById(R.id.filas_cotizacion)

        casa = elegir(R.id.selector_dolar, CASAS, almacen.casa) { casa = it; almacen.casa = it }
        valor = elegir(R.id.selector_valor, VALORES, almacen.valor) { valor = it; almacen.valor = it }
        actualizar.setOnClickListener { descargar() }
        agregar.setOnClickListener { elegirMoneda() }
        findViewById<TextView>(R.id.nota).apply {
            text = Html.fromHtml(getString(R.string.nota_fuente), Html.FROM_HTML_MODE_COMPACT)
            movementMethod = LinkMovementMethod.getInstance()
        }
        prepararCierre()

        // Las últimas cotizaciones guardadas se muestran al instante; las nuevas llegan en onStart.
        val monedas = almacen.monedas
        cotizaciones = Cotizaciones(
            almacen.cargarArgentina(),
            almacen.cargarMundo(),
            monedas.filter { it.origen == Origen.CRIPTO }.mapNotNull { m -> almacen.cargarCripto(m.codigo)?.let { m.codigo to it } }.toMap(),
        )
        monedas.forEach { ponerTarjeta(it) }
        origen = monedas.first().codigo
        mostrarMonedas()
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

    // Los montos tienen el guardado automático apagado (las tarjetas se arman en código): se guarda solo el escrito.
    override fun onSaveInstanceState(estado: Bundle) {
        super.onSaveInstanceState(estado)
        estado.putString(ORIGEN, origen)
        estado.putString(MONTO, tarjetas[origen]?.monto?.text?.toString())
    }

    /** Si Android recrea la pantalla (por ejemplo, al pasar a modo oscuro), vuelve el monto escrito y se recalcula el resto. */
    override fun onRestoreInstanceState(estado: Bundle) {
        super.onRestoreInstanceState(estado)
        val tarjeta = tarjetas[estado.getString(ORIGEN)] ?: return
        origen = tarjeta.moneda.codigo
        ponerTexto(tarjeta.monto, estado.getString(MONTO).orEmpty())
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

    // ---- Monedas en pantalla ----

    private fun ponerTarjeta(moneda: Moneda) {
        val vista = layoutInflater.inflate(R.layout.tarjeta_moneda, contenedorMonedas, false)
        val tarjeta = Tarjeta(moneda, vista, vista.findViewById(R.id.nombre), vista.findViewById(R.id.monto), vista.findViewById(R.id.quitar))
        vista.findViewById<TextView>(R.id.bandera).text = Nombres.bandera(moneda)
        vista.findViewById<TextView>(R.id.codigo).text = moneda.codigo
        tarjeta.nombre.text = nombre(moneda)

        val monto = tarjeta.monto
        monto.id = View.generateViewId()
        monto.isSaveEnabled = false
        monto.tag = "monto_" + moneda.codigo
        tarjeta.nombre.labelFor = monto.id
        monto.addTextChangedListener(Escritura(tarjeta))
        monto.setOnFocusChangeListener { _, foco -> alCambiarFoco(tarjeta, foco) }
        monto.setOnEditorActionListener { _, accion, _ ->
            if (accion != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
            teclado.hideSoftInputFromWindow(monto.windowToken, 0)
            monto.clearFocus()
            true
        }
        // Tocar cualquier parte de la tarjeta lleva al campo.
        vista.setOnClickListener {
            monto.requestFocus()
            teclado.showSoftInput(monto, InputMethodManager.SHOW_IMPLICIT)
        }
        tarjeta.quitar.tag = "quitar_" + moneda.codigo
        tarjeta.quitar.contentDescription = getString(R.string.quitar_moneda, nombres.nombre(moneda))
        tarjeta.quitar.setOnClickListener { quitarMoneda(moneda.codigo) }

        contenedorMonedas.addView(vista)
        tarjetas[moneda.codigo] = tarjeta
    }

    private fun elegirMoneda() {
        val vista = layoutInflater.inflate(R.layout.dialogo_agregar, null)
        val lista = vista.findViewById<ListView>(R.id.lista)
        val adaptador = ListaMonedas(this, nombres, Catalogo.TODAS.filter { it.codigo !in tarjetas })
        lista.adapter = adaptador
        val dialogo = AlertDialog.Builder(this)
            .setTitle(R.string.agregar_titulo)
            .setView(vista)
            .setNegativeButton(R.string.cancelar, null)
            .create()
        lista.setOnItemClickListener { _, _, posicion, _ ->
            val moneda = adaptador.getItem(posicion) ?: return@setOnItemClickListener
            dialogo.dismiss()
            agregarMoneda(moneda)
        }
        vista.findViewById<EditText>(R.id.buscador).addTextChangedListener(object : CambioDeTexto() {
            override fun afterTextChanged(texto: Editable) = adaptador.filtrar(texto.toString())
        })
        dialogo.show()
    }

    private fun agregarMoneda(moneda: Moneda) {
        if (tarjetas.size >= Catalogo.MAXIMO || moneda.codigo in tarjetas) return
        if (moneda.origen == Origen.CRIPTO && moneda.codigo !in cotizaciones.criptos) {
            almacen.cargarCripto(moneda.codigo)?.let { cotizaciones = cotizaciones.copy(criptos = cotizaciones.criptos + (moneda.codigo to it)) }
        }
        ponerTarjeta(moneda)
        guardarMonedas()
        mostrarMonedas()
        // Su monto se calcula ya con lo guardado, y se pide su cotización al día.
        mostrarCotizaciones()
        if (moneda.origen != Origen.PESO) descargar()
    }

    private fun quitarMoneda(codigo: String) {
        if (tarjetas.size <= Catalogo.MINIMO) return
        val tarjeta = tarjetas.remove(codigo) ?: return
        contenedorMonedas.removeView(tarjeta.vista)
        if (origen == codigo) origen = tarjetas.keys.first()
        guardarMonedas()
        mostrarMonedas()
        mostrarCotizaciones()
    }

    private fun guardarMonedas() {
        almacen.monedas = tarjetas.values.map { it.moneda }
    }

    /** Hasta [Catalogo.MAXIMO] monedas y al menos [Catalogo.MINIMO]; el selector del dólar, solo si se usa. */
    private fun mostrarMonedas() {
        agregar.visibility = if (tarjetas.size < Catalogo.MAXIMO) View.VISIBLE else View.GONE
        val sePuedeQuitar = tarjetas.size > Catalogo.MINIMO
        tarjetas.values.forEach { it.quitar.visibility = if (sePuedeQuitar) View.VISIBLE else View.GONE }
        val usaDolar = tarjetas.values.any { it.moneda.origen == Origen.DOLAR || it.moneda.origen == Origen.MUNDO }
        etiquetaDolar.visibility = if (usaDolar) View.VISIBLE else View.GONE
        selectorDolar.visibility = if (usaDolar) View.VISIBLE else View.GONE
    }

    /** El nombre en pantalla: el dólar lleva el tipo elegido (Dólar blue). */
    private fun nombre(moneda: Moneda): String =
        if (moneda.origen == Origen.DOLAR) getString(R.string.dolar_casa, getString(NOMBRES_CASAS.getValue(casa)))
        else nombres.nombre(moneda)

    // ---- Montos y conversión ----

    /** Con el foco, el monto queda sin separador de miles para editarlo; sin el foco, con separador. */
    private fun alCambiarFoco(tarjeta: Tarjeta, foco: Boolean) {
        val valor = Formato.leer(tarjeta.monto.text.toString()) ?: return
        val decimales = tarjeta.moneda.decimales
        ponerTexto(tarjeta.monto, if (foco) Formato.editable(valor, decimales) else Formato.mostrar(valor, decimales))
        if (foco) tarjeta.monto.selectAll()
    }

    private inner class Escritura(private val tarjeta: Tarjeta) : CambioDeTexto() {
        override fun afterTextChanged(texto: Editable) {
            if (cambiandoTexto) return
            val escrito = texto.toString()
            val limpio = Formato.normalizar(escrito, tarjeta.moneda.decimales)
            if (limpio != escrito) {
                // Se corrige en el lugar, sin setText, para que el teclado no se reinicie.
                val cursor = Selection.getSelectionEnd(texto) + limpio.length - escrito.length
                cambiandoTexto = true
                texto.replace(0, texto.length, limpio)
                cambiandoTexto = false
                Selection.setSelection(texto, cursor.coerceIn(0, limpio.length))
            }
            origen = tarjeta.moneda.codigo
            convertir()
        }
    }

    /** Calcula las otras monedas a partir de la que se escribió, con el dólar y el valor elegidos. */
    private fun convertir() {
        val de = tarjetas[origen] ?: return
        val monto = Formato.leer(de.monto.text.toString())
        for (tarjeta in tarjetas.values) {
            if (tarjeta === de) continue
            val resultado = monto?.let { cotizaciones.convertir(it, de.moneda, tarjeta.moneda, casa, valor) }
            val decimales = tarjeta.moneda.decimales
            ponerTexto(tarjeta.monto, when {
                resultado == null -> ""
                tarjeta.monto.hasFocus() -> Formato.editable(resultado, decimales)
                else -> Formato.mostrar(resultado, decimales)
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
        if (descargando) {
            pendiente = true
            return
        }
        descargando = true
        mostrarEstado()
        val monedas = tarjetas.values.map { it.moneda }
        val actuales = cotizaciones
        val hilo = ejecutor ?: Executors.newSingleThreadExecutor().also { ejecutor = it }
        hilo.execute {
            val resultado = actualizacion.ejecutar(monedas, actuales, System.currentTimeMillis())
            principal.post { terminarDescarga(resultado) }
        }
    }

    private fun terminarDescarga(resultado: Resultado) {
        if (isDestroyed) return
        descargando = false
        // Se suman a lo que hay: mientras tanto pudo haberse agregado una cripto con su cotización guardada.
        val nuevas = resultado.cotizaciones
        cotizaciones = Cotizaciones(nuevas.argentina, nuevas.mundo, cotizaciones.criptos + nuevas.criptos)
        problemas = resultado.problemas
        if (problemas.isEmpty()) alDia = System.currentTimeMillis()
        mostrarCotizaciones()
        mostrarEstado()
        if (pendiente) {
            pendiente = false
            descargar()
        } else if (visible) {
            principal.postDelayed(refresco, INTERVALO_MS)
        }
    }

    /** El panel con la cotización de cada moneda en pantalla (menos el peso) y la conversión. */
    private fun mostrarCotizaciones() {
        tituloCotizacion.text = getString(R.string.cotizacion_titulo, getString(NOMBRES_VALORES.getValue(valor)))
        filasCotizacion.removeAllViews()
        for (tarjeta in tarjetas.values) {
            val moneda = tarjeta.moneda
            tarjeta.nombre.text = nombre(moneda)
            if (moneda.origen == Origen.PESO) continue
            val fila = layoutInflater.inflate(R.layout.fila_cotizacion, filasCotizacion, false)
            fila.tag = "fila_" + moneda.codigo
            fila.findViewById<TextView>(R.id.fila_nombre).text = nombre(moneda)
            fila.findViewById<TextView>(R.id.fila_valor).text =
                cotizaciones.pesosPor(moneda, casa, valor)?.let { Formato.pesos(it) } ?: getString(R.string.sin_dato)
            fila.findViewById<TextView>(R.id.fila_detalle).text = detalle(moneda)
            filasCotizacion.addView(fila)
        }
        convertir()
    }

    private fun detalle(moneda: Moneda): String = when (moneda.origen) {
        Origen.PESO -> ""
        Origen.DOLAR -> cotizaciones.dolar(casa)?.let { compraYVenta(it) }.orEmpty()
        Origen.OFICIAL -> cotizaciones.argentina?.oficiales?.get(moneda.codigo)?.let { compraYVenta(it) }.orEmpty()
        Origen.CRIPTO -> cotizaciones.criptos[moneda.codigo]?.let {
            val exchanges = resources.getQuantityString(R.plurals.exchanges, it.exchanges, it.exchanges)
            getString(R.string.detalle_cripto, compra(it.cotizacion), Formato.pesos(it.cotizacion.venta), exchanges, Formato.diaYHora(it.cotizacion.fecha))
        }.orEmpty()
        Origen.MUNDO -> {
            val unidades = cotizaciones.porDolar(moneda)
            val mundo = cotizaciones.mundo
            if (unidades == null || mundo == null) ""
            else getString(R.string.detalle_mundo, Formato.mostrar(unidades), moneda.codigo, getString(NOMBRES_CASAS.getValue(casa)), Formato.diaYHora(mundo.actualizado))
        }
    }

    private fun compraYVenta(cotizacion: Cotizacion): String =
        getString(R.string.detalle_cotizacion, compra(cotizacion), Formato.pesos(cotizacion.venta), Formato.diaYHora(cotizacion.fecha))

    private fun compra(cotizacion: Cotizacion): String = cotizacion.compraValida?.let { Formato.pesos(it) } ?: getString(R.string.sin_dato)

    private fun mostrarEstado() {
        actualizar.isEnabled = !descargando
        actualizar.setText(if (descargando) R.string.actualizando else R.string.actualizar)
        // Si alguna fuente falló, se avisa con la fecha de la cotización guardada más vieja de las que fallaron.
        val guardadaDel = problemas.mapNotNull { it.guardadaDel }.minOrNull()
        val primera = problemas.firstOrNull()
        val ultima = cotizaciones.ultimaObtenida()
        estado.text = when {
            primera == null && alDia > 0 -> getString(R.string.estado_al_dia, Formato.hora(alDia))
            // Al abrir, hasta que llegan las nuevas, se ve cuándo se obtuvieron las guardadas.
            primera == null && ultima != null -> getString(R.string.estado_guardada, Formato.diaYHora(ultima))
            primera == null -> getString(R.string.estado_buscando)
            problemas.any { it.sinConexion } && guardadaDel != null -> getString(R.string.estado_sin_conexion, Formato.diaYHora(guardadaDel))
            problemas.any { it.sinConexion } -> getString(R.string.estado_sin_conexion_sin_datos)
            guardadaDel != null -> getString(R.string.estado_fuente, primera.fuente, Formato.diaYHora(guardadaDel))
            else -> getString(R.string.estado_fuente_sin_datos, primera.fuente)
        }
        val conAviso = primera != null
        filaEstado.setBackgroundResource(if (conAviso) R.drawable.estado_aviso else R.drawable.estado_normal)
        estado.setTextColor(getColor(if (conAviso) R.color.aviso_texto else R.color.texto_secundario))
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

    /** Un TextWatcher que solo escucha el final del cambio. */
    private abstract class CambioDeTexto : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, inicio: Int, cuenta: Int, despues: Int) = Unit
        override fun onTextChanged(s: CharSequence, inicio: Int, antes: Int, cuenta: Int) = Unit
    }

    private companion object {
        /** Cada cuánto se actualizan las cotizaciones mientras la app está a la vista. */
        const val INTERVALO_MS = 60_000L
        const val ORIGEN = "origen"
        const val MONTO = "monto"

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
