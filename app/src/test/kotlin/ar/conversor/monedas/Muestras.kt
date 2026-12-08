package ar.conversor.monedas

/** Respuestas de DolarApi como las del 08/12/2026, para las pruebas. */
object Muestras {

    const val DOLARES = """
        [{"moneda":"USD","casa":"oficial","nombre":"Oficial","compra":1595,"venta":1645,"fechaActualizacion":"2026-12-04T18:55:00.000Z"},
         {"moneda":"USD","casa":"blue","nombre":"Blue","compra":1640,"venta":1660,"fechaActualizacion":"2026-12-08T16:06:00.000Z"},
         {"moneda":"USD","casa":"bolsa","nombre":"Bolsa","compra":1612.5,"venta":1662.9,"fechaActualizacion":"2026-12-08T16:06:00.000Z"},
         {"moneda":"USD","casa":"tarjeta","nombre":"Tarjeta","compra":2073.5,"venta":2138.5,"fechaActualizacion":"2026-12-04T18:55:00.000Z"}]
    """

    const val REAL =
        """{"moneda":"BRL","casa":"oficial","nombre":"Real Brasileño","compra":280.5075,"venta":280.6515,"fechaActualizacion":"2026-12-08T12:57:00.000Z"}"""
}
