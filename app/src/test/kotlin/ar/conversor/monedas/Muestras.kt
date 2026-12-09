package ar.conversor.monedas

/** Respuestas de las tres fuentes como las del 08/12/2026, para las pruebas. */
object Muestras {

    /** DolarApi /v1/dolares. */
    const val DOLARES = """
        [{"moneda":"USD","casa":"oficial","nombre":"Oficial","compra":1595,"venta":1645,"fechaActualizacion":"2026-12-04T18:55:00.000Z"},
         {"moneda":"USD","casa":"blue","nombre":"Blue","compra":1640,"venta":1660,"fechaActualizacion":"2026-12-08T16:06:00.000Z"},
         {"moneda":"USD","casa":"bolsa","nombre":"Bolsa","compra":1612.5,"venta":1662.9,"fechaActualizacion":"2026-12-08T16:06:00.000Z"},
         {"moneda":"USD","casa":"tarjeta","nombre":"Tarjeta","compra":2073.5,"venta":2138.5,"fechaActualizacion":"2026-12-04T18:55:00.000Z"}]
    """

    /** DolarApi /v1/cotizaciones. */
    const val OFICIALES = """
        [{"moneda":"USD","casa":"oficial","nombre":"Dólar","compra":1595,"venta":1645,"fechaActualizacion":"2026-12-08T17:59:00.000Z"},
         {"moneda":"EUR","casa":"oficial","nombre":"Euro","compra":1743.5392,"venta":1757.3261,"fechaActualizacion":"2026-12-08T17:59:00.000Z"},
         {"moneda":"BRL","casa":"oficial","nombre":"Real Brasileño","compra":280.5075,"venta":280.6515,"fechaActualizacion":"2026-12-08T12:57:00.000Z"},
         {"moneda":"CLP","casa":"oficial","nombre":"Peso Chileno","compra":1.5765,"venta":1.5765,"fechaActualizacion":"2026-12-08T18:00:00.000Z"},
         {"moneda":"UYU","casa":"oficial","nombre":"Peso Uruguayo","compra":39.2848,"venta":39.2851,"fechaActualizacion":"2026-12-08T17:59:00.000Z"}]
    """

    /** ExchangeRate-API /v6/latest/USD (recortado). La próxima actualización está lejos, para que las pruebas no dependan de la fecha. */
    const val MUNDO = """
        {"result":"success","time_last_update_unix":1796774552,"time_next_update_unix":4102444800,"base_code":"USD",
         "rates":{"USD":1,"ARS":1619.0835,"EUR":0.920685,"MXN":19.880888,"PYG":6313.532553}}
    """

    /**
     * CriptoYa /api/btc/ars/1 (recortado): tres exchanges vigentes, uno con precios de hace más de un día
     * y otro sin precio, que no se usan. Mediana de compras 81.000.000 y de ventas 84.100.000.
     */
    const val CRIPTO_BTC = """
        {"ripio":{"ask":84000000,"totalAsk":84000000,"bid":80000000,"totalBid":80000000,"time":1796784000},
         "lemoncash":{"ask":84200000,"totalAsk":84500000,"bid":81500000,"totalBid":81200000,"time":1796784010},
         "belo":{"ask":84100000,"totalAsk":84100000,"bid":81000000,"totalBid":81000000,"time":1796784020},
         "viejo":{"ask":1,"totalAsk":1,"bid":1,"totalBid":1,"time":1796000000},
         "sinprecio":{"ask":0,"totalAsk":0,"bid":0,"totalBid":0,"time":1796784020}}
    """
}
