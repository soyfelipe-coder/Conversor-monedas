package ar.conversor.monedas

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * La lista para agregar una moneda, por grupos (Argentina, cripto, resto del mundo), con un buscador
 * por nombre o por código que no distingue tildes ni mayúsculas.
 */
class ListaMonedas(contexto: Context, nombres: Nombres, disponibles: List<Moneda>) : BaseAdapter() {

    /** Una fila: el título de un grupo ([moneda] null) o una moneda. */
    private class Fila(val moneda: Moneda?, val texto: String)

    private val inflador = LayoutInflater.from(contexto)
    /** Cada grupo, con su título y sus monedas con nombre. */
    private val grupos: List<Pair<String, List<Pair<Moneda, String>>>>
    private var filas: List<Fila> = emptyList()

    init {
        val conNombre = disponibles.map { it to nombres.nombre(it) }
        val orden = Collator.getInstance(Nombres.LOCALE).apply { strength = Collator.PRIMARY }
        grupos = listOf(
            contexto.getString(R.string.grupo_argentina) to conNombre.filter { it.first.origen in ARGENTINA },
            contexto.getString(R.string.grupo_cripto) to conNombre.filter { it.first.origen == Origen.CRIPTO },
            contexto.getString(R.string.grupo_mundo) to conNombre.filter { it.first.origen == Origen.MUNDO }
                .sortedWith(compareBy(orden) { it.second }),
        )
        filtrar("")
    }

    fun filtrar(busqueda: String) {
        val buscado = sinTildes(busqueda.trim())
        filas = grupos.flatMap { (titulo, monedas) ->
            val coinciden = monedas.filter { (moneda, nombre) ->
                buscado.isEmpty() || sinTildes(nombre).contains(buscado) || sinTildes(moneda.codigo).contains(buscado)
            }
            if (coinciden.isEmpty()) emptyList() else listOf(Fila(null, titulo)) + coinciden.map { Fila(it.first, it.second) }
        }
        notifyDataSetChanged()
    }

    override fun getCount() = filas.size

    /** La moneda de la fila, o null si es el título de un grupo. */
    override fun getItem(posicion: Int): Moneda? = filas[posicion].moneda

    override fun getItemId(posicion: Int) = posicion.toLong()

    override fun getViewTypeCount() = 2

    override fun getItemViewType(posicion: Int) = if (filas[posicion].moneda == null) TITULO else MONEDA

    override fun areAllItemsEnabled() = false

    override fun isEnabled(posicion: Int) = filas[posicion].moneda != null

    override fun getView(posicion: Int, reciclada: View?, padre: ViewGroup): View {
        val fila = filas[posicion]
        val moneda = fila.moneda
        if (moneda == null) {
            val vista = reciclada ?: inflador.inflate(R.layout.item_grupo, padre, false)
            (vista as TextView).text = fila.texto
            return vista
        }
        val vista = reciclada ?: inflador.inflate(R.layout.item_moneda, padre, false)
        vista.findViewById<TextView>(R.id.item_bandera).text = Nombres.bandera(moneda)
        vista.findViewById<TextView>(R.id.item_nombre).text = fila.texto
        vista.findViewById<TextView>(R.id.item_codigo).text = moneda.codigo
        vista.tag = "opcion_" + moneda.codigo
        return vista
    }

    private companion object {
        const val TITULO = 0
        const val MONEDA = 1
        val ARGENTINA = setOf(Origen.PESO, Origen.DOLAR, Origen.OFICIAL)
        val MARCAS = Regex("\\p{M}+")

        fun sinTildes(texto: String): String =
            Normalizer.normalize(texto, Normalizer.Form.NFD).replace(MARCAS, "").lowercase(Locale.ROOT)
    }
}
