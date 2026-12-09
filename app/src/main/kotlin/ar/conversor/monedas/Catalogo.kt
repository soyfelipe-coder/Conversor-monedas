package ar.conversor.monedas

/** De dónde sale la cotización en pesos de cada moneda. */
enum class Origen {
    /** El peso argentino: todas las conversiones pasan por él. */
    PESO,

    /** El dólar del tipo elegido arriba (oficial, blue, MEP o tarjeta), de DolarApi. */
    DOLAR,

    /** Cotización oficial en Argentina, de DolarApi. */
    OFICIAL,

    /** Mediana de los exchanges argentinos, de CriptoYa. */
    CRIPTO,

    /** Resto del mundo: unidades por dólar de ExchangeRate-API, pasadas a pesos con el dólar elegido. */
    MUNDO,
}

/**
 * Una moneda que se puede tener en pantalla. [decimales]: los que se pueden escribir y los mínimos que se muestran.
 * [nombre]: su nombre en los recursos; 0 para las del resto del mundo, que toman el de Android.
 */
class Moneda(val codigo: String, val origen: Origen, val decimales: Int = 2, val nombre: Int = 0)

object Catalogo {

    const val MAXIMO = 5
    const val MINIMO = 2

    val PESO = Moneda("ARS", Origen.PESO, nombre = R.string.nombre_ars)
    val DOLAR = Moneda("USD", Origen.DOLAR, nombre = R.string.nombre_usd)

    /** Las que DolarApi cotiza en pesos, además del dólar. */
    val OFICIALES = listOf(
        Moneda("EUR", Origen.OFICIAL, nombre = R.string.nombre_eur),
        Moneda("BRL", Origen.OFICIAL, nombre = R.string.nombre_brl),
        Moneda("CLP", Origen.OFICIAL, nombre = R.string.nombre_clp),
        Moneda("UYU", Origen.OFICIAL, nombre = R.string.nombre_uyu),
    )

    /** Las que CriptoYa cotiza en pesos en varios exchanges argentinos. */
    val CRIPTOS = listOf(
        Moneda("BTC", Origen.CRIPTO, 8, R.string.nombre_btc),
        Moneda("ETH", Origen.CRIPTO, 8, R.string.nombre_eth),
        Moneda("USDT", Origen.CRIPTO, 2, R.string.nombre_usdt),
        Moneda("USDC", Origen.CRIPTO, 2, R.string.nombre_usdc),
        Moneda("DAI", Origen.CRIPTO, 2, R.string.nombre_dai),
        Moneda("SOL", Origen.CRIPTO, 6, R.string.nombre_sol),
        Moneda("BNB", Origen.CRIPTO, 6, R.string.nombre_bnb),
        Moneda("LTC", Origen.CRIPTO, 6, R.string.nombre_ltc),
        Moneda("XRP", Origen.CRIPTO, 4, R.string.nombre_xrp),
        Moneda("ADA", Origen.CRIPTO, 4, R.string.nombre_ada),
        Moneda("DOGE", Origen.CRIPTO, 4, R.string.nombre_doge),
    )

    /**
     * Las de ExchangeRate-API que tienen nombre en Android, sin las de arriba ni las que ya no circulan
     * (kuna croata, leone viejo, dólar zimbabuense, florín antillano) o no son monedas (UF chilena, DEG del FMI).
     */
    private const val CODIGOS_MUNDO =
        "AED AFN ALL AMD AOA AUD AWG AZN BAM BBD BDT BGN BHD BIF BMD BND BOB BSD BTN BWP BYN BZD CAD CDF " +
            "CHF CNY COP CRC CUP CVE CZK DJF DKK DOP DZD EGP ERN ETB FJD FKP GBP GEL GHS GIP GMD GNF GTQ GYD " +
            "HKD HNL HTG HUF IDR ILS INR IQD IRR ISK JMD JOD JPY KES KGS KHR KMF KRW KWD KYD KZT LAK LBP LKR " +
            "LRD LSL LYD MAD MDL MGA MKD MMK MNT MOP MRU MUR MVR MWK MXN MYR MZN NAD NGN NIO NOK NPR NZD OMR " +
            "PAB PEN PGK PHP PKR PLN PYG QAR RON RSD RUB RWF SAR SBD SCR SDG SEK SGD SHP SLE SOS SRD SSP STN " +
            "SYP SZL THB TJS TMT TND TOP TRY TTD TWD TZS UAH UGX UZS VES VND VUV WST XAF XCD XCG XOF XPF YER " +
            "ZAR ZMW ZWG"

    val MUNDO = CODIGOS_MUNDO.split(' ').map { Moneda(it, Origen.MUNDO) }

    val TODAS = listOf(PESO, DOLAR) + OFICIALES + CRIPTOS + MUNDO

    private val porCodigo = TODAS.associateBy { it.codigo }

    /** Las que se ven la primera vez. */
    val POR_DEFECTO = listOf("ARS", "BRL", "USD").map { porCodigo.getValue(it) }

    fun buscar(codigo: String): Moneda? = porCodigo[codigo]
}
