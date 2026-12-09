// La lógica de la versión web, igual que la de Android: catálogo, formato, fuentes, cotizaciones y lo guardado.

// ---- Catálogo ----

export const MAXIMO = 5;
export const MINIMO = 2;

/** De dónde sale la cotización en pesos de cada moneda. */
export const Origen = Object.freeze({
  PESO: 'peso', // el peso argentino: todas las conversiones pasan por él
  DOLAR: 'dolar', // el dólar del tipo elegido (oficial, blue, MEP o tarjeta), de DolarApi
  OFICIAL: 'oficial', // cotización oficial en Argentina, de DolarApi
  CRIPTO: 'cripto', // mediana de los exchanges argentinos, de CriptoYa
  MUNDO: 'mundo', // unidades por dólar de ExchangeRate-API, pasadas a pesos con el dólar elegido
});

/** Qué valor de cada cotización se usa para convertir. */
export const Valor = Object.freeze({ PROMEDIO: 'promedio', COMPRA: 'compra', VENTA: 'venta' });

const moneda = (codigo, origen, decimales = 2) => Object.freeze({ codigo, origen, decimales });

export const PESO = moneda('ARS', Origen.PESO);
export const DOLAR = moneda('USD', Origen.DOLAR);
export const OFICIALES = ['EUR', 'BRL', 'CLP', 'UYU'].map((c) => moneda(c, Origen.OFICIAL));
export const CRIPTOS = [
  ['BTC', 8], ['ETH', 8], ['USDT', 2], ['USDC', 2], ['DAI', 2], ['SOL', 6],
  ['BNB', 6], ['LTC', 6], ['XRP', 4], ['ADA', 4], ['DOGE', 4],
].map(([c, d]) => moneda(c, Origen.CRIPTO, d));

/**
 * Las de ExchangeRate-API, sin las de arriba ni las que ya no circulan (kuna croata, leone viejo,
 * dólar zimbabuense, florín antillano) o no son monedas (UF chilena, DEG del FMI).
 */
const CODIGOS_MUNDO =
  'AED AFN ALL AMD AOA AUD AWG AZN BAM BBD BDT BGN BHD BIF BMD BND BOB BSD BTN BWP BYN BZD CAD CDF ' +
  'CHF CNY COP CRC CUP CVE CZK DJF DKK DOP DZD EGP ERN ETB FJD FKP GBP GEL GHS GIP GMD GNF GTQ GYD ' +
  'HKD HNL HTG HUF IDR ILS INR IQD IRR ISK JMD JOD JPY KES KGS KHR KMF KRW KWD KYD KZT LAK LBP LKR ' +
  'LRD LSL LYD MAD MDL MGA MKD MMK MNT MOP MRU MUR MVR MWK MXN MYR MZN NAD NGN NIO NOK NPR NZD OMR ' +
  'PAB PEN PGK PHP PKR PLN PYG QAR RON RSD RUB RWF SAR SBD SCR SDG SEK SGD SHP SLE SOS SRD SSP STN ' +
  'SYP SZL THB TJS TMT TND TOP TRY TTD TWD TZS UAH UGX UZS VES VND VUV WST XAF XCD XCG XOF XPF YER ' +
  'ZAR ZMW ZWG';

export const MUNDO = CODIGOS_MUNDO.split(' ').map((c) => moneda(c, Origen.MUNDO));
export const TODAS = [PESO, DOLAR, ...OFICIALES, ...CRIPTOS, ...MUNDO];

const porCodigo = new Map(TODAS.map((m) => [m.codigo, m]));

export const buscar = (codigo) => porCodigo.get(codigo) ?? null;

/** Las que se ven la primera vez. */
export const POR_DEFECTO = ['ARS', 'BRL', 'USD'].map(buscar);

// ---- Nombres y banderas ----

export const LOCALE = 'es-AR';

const NOMBRES = {
  ARS: 'Peso argentino', USD: 'Dólar estadounidense', EUR: 'Euro', BRL: 'Real brasileño',
  CLP: 'Peso chileno', UYU: 'Peso uruguayo', BTC: 'Bitcoin', ETH: 'Ethereum', USDT: 'Tether (USDT)',
  USDC: 'USD Coin (USDC)', DAI: 'Dai', SOL: 'Solana', BNB: 'BNB', LTC: 'Litecoin', XRP: 'XRP',
  ADA: 'Cardano', DOGE: 'Dogecoin',
};

let nombresDelSistema = null;

/** El nombre en castellano: los de arriba, o el que trae el sistema para las del resto del mundo. */
export function nombre(m) {
  if (NOMBRES[m.codigo]) return NOMBRES[m.codigo];
  try {
    nombresDelSistema ??= new Intl.DisplayNames([LOCALE], { type: 'currency' });
    const texto = nombresDelSistema.of(m.codigo) || m.codigo;
    return texto.charAt(0).toLocaleUpperCase(LOCALE) + texto.slice(1);
  } catch {
    return m.codigo;
  }
}

/** La bandera del país, que son las dos primeras letras del código (EUR da la de la Unión Europea). */
export function bandera(m) {
  if (m.origen === Origen.CRIPTO) return '🪙';
  // Las que empiezan con X son de varios países (franco CFA, dólar del Caribe Oriental...).
  if (m.codigo.startsWith('X')) return '🌐';
  return [...m.codigo.slice(0, 2)].map((l) => String.fromCodePoint(0x1f1e6 + l.charCodeAt(0) - 65)).join('');
}

// ---- Formato: 1.660,50 y 08/12 14:32 ----

/** Dígitos de la parte entera que se pueden escribir en un campo. */
const MAX_ENTEROS = 15;
/** Los decimales que se pueden llegar a mostrar en un valor menor que 1. */
const MAX_MOSTRADOS = 8;

function decimalesPara(valor, minimos) {
  const absoluto = Math.abs(valor);
  if (absoluto === 0 || absoluto >= 1 || Number.isNaN(absoluto)) return minimos;
  return Math.max(minimos, Math.min(MAX_MOSTRADOS, Math.ceil(-Math.log10(absoluto)) + 1));
}

/** El valor redondeado a [maximos] decimales y sin los ceros de más (deja al menos [minimos]): ["1234", "5"]. */
function partes(valor, minimos, maximos) {
  const absoluto = Math.abs(valor);
  // toFixed pasa a notación científica desde 1e21 (puede pasar con montos enormes en bitcoin).
  let [entero, decimal = ''] = absoluto >= 1e21 ? [BigInt(Math.round(absoluto)).toString()] : absoluto.toFixed(maximos).split('.');
  decimal = decimal.padEnd(minimos, '0');
  while (decimal.length > minimos && decimal.endsWith('0')) decimal = decimal.slice(0, -1);
  const signo = valor < 0 && /[1-9]/.test(entero + decimal) ? '-' : '';
  return [signo + entero, decimal];
}

/**
 * Para mostrar: 1.660,50. Con al menos dos decimales, hasta [decimales] (los de la moneda), o más si el
 * valor es menor que 1, para que se vean dos cifras: 0,0012 y no 0,00.
 */
export function mostrar(valor, decimales = 2) {
  const [entero, decimal] = partes(valor, 2, Math.max(2, decimalesPara(valor, decimales)));
  return entero.replace(/\B(?=(\d{3})+(?!\d))/g, '.') + ',' + decimal;
}

/** Para mostrar con el signo: $ 1.660,50. */
export const pesos = (valor) => '$ ' + mostrar(valor);

/** Para editar, sin separador de miles ni decimales de más: 1660,5. */
export function editable(valor, decimales = 2) {
  const [entero, decimal] = partes(valor, 0, decimales);
  return decimal ? entero + ',' + decimal : entero;
}

/** Lee lo que hay en un campo (con o sin separador de miles); null si está vacío. */
export function leer(texto) {
  const limpio = texto.replaceAll('.', '').replace(',', '.');
  return /^\d+(\.\d*)?$|^\.\d+$/.test(limpio) ? Number(limpio) : null;
}

/**
 * Deja en lo que se escribe solo dígitos y una coma decimal: el punto también cuenta como coma
 * (hay teclados que solo tienen punto), con hasta [MAX_ENTEROS] enteros y [maxDecimales] decimales.
 */
export function normalizar(texto, maxDecimales = 2) {
  let limpio = '';
  let coma = false;
  let enteros = 0;
  let decimales = 0;
  for (const c of texto) {
    if (c >= '0' && c <= '9') {
      if (!coma && enteros < MAX_ENTEROS) { limpio += c; enteros++; }
      else if (coma && decimales < maxDecimales) { limpio += c; decimales++; }
    } else if ((c === ',' || c === '.') && !coma) {
      if (limpio === '') limpio = '0';
      limpio += ',';
      coma = true;
    }
  }
  return limpio;
}

const dos = (n) => String(n).padStart(2, '0');

/** Una fecha ISO de la fuente o en milisegundos, en hora local: 08/12 13:06. Vacío si no se entiende. */
export function diaYHora(fecha) {
  const d = new Date(typeof fecha === 'number' ? fecha : Date.parse(fecha));
  if (Number.isNaN(d.getTime())) return '';
  return `${dos(d.getDate())}/${dos(d.getMonth() + 1)} ${hora(d.getTime())}`;
}

export function hora(milisegundos) {
  const d = new Date(milisegundos);
  return `${dos(d.getHours())}:${dos(d.getMinutes())}`;
}

// ---- Cotizaciones ----

/** Una cotización en pesos. [fecha]: la de la fuente, en ISO (vacía si no la informa). */
export class Cotizacion {
  constructor(compra, venta, fecha) {
    this.compra = compra;
    this.venta = venta;
    this.fecha = fecha;
  }

  /** La compra, si la fuente la informó. */
  get compraValida() {
    return this.compra > 0 ? this.compra : null;
  }

  /** El valor con el que se convierte; null si hace falta la compra y la fuente no la informó. */
  valor(tipo) {
    const compra = this.compraValida;
    if (tipo === Valor.VENTA) return this.venta;
    if (tipo === Valor.COMPRA) return compra;
    return compra === null ? null : (compra + this.venta) / 2;
  }
}

/**
 * Todas las cotizaciones conocidas. Es inmutable: cuando llegan datos nuevos se arma otra.
 * - argentina: DolarApi, { dolares (por casa: oficial, blue, bolsa...), oficiales (por código), obtenido }
 * - mundo: ExchangeRate-API, { porDolar (unidades de cada moneda por dólar), actualizado, proxima, obtenido }
 * - criptos: CriptoYa, por código { cotizacion, exchanges, obtenido }
 */
export class Cotizaciones {
  constructor(argentina = null, mundo = null, criptos = {}) {
    this.argentina = argentina;
    this.mundo = mundo;
    this.criptos = criptos;
    Object.freeze(this);
  }

  dolar(casa) {
    return this.argentina?.dolares[casa] ?? null;
  }

  /** Cuántas unidades de [m] vale un dólar (solo las del resto del mundo). */
  porDolar(m) {
    const unidades = this.mundo?.porDolar[m.codigo];
    return unidades > 0 ? unidades : null;
  }

  /** Cuántos pesos vale una unidad de [m]; null si falta alguna cotización. */
  pesosPor(m, casa, valor) {
    switch (m.origen) {
      case Origen.PESO: return 1;
      case Origen.DOLAR: return this.dolar(casa)?.valor(valor) ?? null;
      case Origen.OFICIAL: return this.argentina?.oficiales[m.codigo]?.valor(valor) ?? null;
      case Origen.CRIPTO: return this.criptos[m.codigo]?.cotizacion.valor(valor) ?? null;
      default: {
        const pesosPorDolar = this.dolar(casa)?.valor(valor) ?? null;
        const unidades = this.porDolar(m);
        return pesosPorDolar === null || unidades === null ? null : pesosPorDolar / unidades;
      }
    }
  }

  /** Convierte [monto] de [de] a [a], pasando por pesos; null si falta alguna cotización. */
  convertir(monto, de, a, casa, valor) {
    const pesosOrigen = this.pesosPor(de, casa, valor);
    const pesosDestino = this.pesosPor(a, casa, valor);
    return pesosOrigen === null || pesosDestino === null ? null : (monto * pesosOrigen) / pesosDestino;
  }

  /** Cuándo se obtuvo la cotización guardada más reciente; null si no hay ninguna. */
  ultimaObtenida() {
    const tiempos = [this.argentina?.obtenido, this.mundo?.obtenido, ...Object.values(this.criptos).map((c) => c.obtenido)]
      .filter((t) => t != null);
    return tiempos.length ? Math.max(...tiempos) : null;
  }
}

// ---- Fuentes ----

/** La fuente respondió, pero con un error o con datos que no se entienden. */
export class FuenteInvalida extends Error {}

/** No se pudo llegar a la fuente: sin conexión o sin respuesta a tiempo. */
export class SinConexion extends Error {}

const ESPERA_MS = 8000;
/** Los precios de un exchange que tienen más de un día respecto del más nuevo no se usan. */
const ANTIGUEDAD_MAXIMA_S = 24 * 60 * 60;

/** Las tres fuentes, gratuitas y sin clave. */
export const Fuente = {
  DOLARAPI: 'https://dolarapi.com/v1/',
  EXCHANGERATE: 'https://open.er-api.com/v6/',
  CRIPTOYA: 'https://criptoya.com/api/',

  /** Lo que devolvió DolarApi, tal cual, para guardarlo como la última cotización. */
  async descargarArgentina() {
    const [dolares, oficiales] = await Promise.all([pedir(this.DOLARAPI + 'dolares'), pedir(this.DOLARAPI + 'cotizaciones')]);
    return { dolares, oficiales };
  },

  descargarMundo() {
    return pedir(this.EXCHANGERATE + 'latest/USD');
  },

  descargarCripto(codigo) {
    return pedir(this.CRIPTOYA + codigo.toLowerCase() + '/ars/1');
  },

  leerArgentina(dolares, oficiales, obtenido) {
    const porCasa = porClave(json(dolares), 'casa');
    if (!Object.keys(porCasa).length) throw new FuenteInvalida('DolarApi: no vino ninguna cotización del dólar');
    return { dolares: porCasa, oficiales: porClave(json(oficiales), 'moneda'), obtenido };
  },

  leerMundo(texto, obtenido) {
    const raiz = json(texto);
    if (raiz?.result !== 'success') throw new FuenteInvalida('ExchangeRate-API: ' + raiz?.['error-type']);
    const tasas = raiz.rates;
    const actualizado = Number(raiz.time_last_update_unix);
    const proxima = Number(raiz.time_next_update_unix);
    if (typeof tasas !== 'object' || tasas === null || !actualizado || !proxima) throw new FuenteInvalida('ExchangeRate-API: faltan datos');
    const porDolar = {};
    for (const [codigo, valor] of Object.entries(tasas)) porDolar[codigo] = Number(valor);
    return { porDolar, actualizado: actualizado * 1000, proxima: proxima * 1000, obtenido };
  },

  /** Toma la mediana de las compras y de las ventas de los exchanges con precio, para que uno raro no la mueva. */
  leerCripto(texto, obtenido) {
    const raiz = json(texto);
    if (typeof raiz !== 'object' || raiz === null) throw new FuenteInvalida('CriptoYa: respuesta inesperada');
    const precios = Object.values(raiz).filter((e) => typeof e === 'object' && e !== null && Number(e.ask) > 0 && Number(e.bid) > 0);
    const masNuevo = Math.max(0, ...precios.map((e) => Number(e.time) || 0));
    const vigentes = precios.filter((e) => masNuevo - (Number(e.time) || 0) <= ANTIGUEDAD_MAXIMA_S);
    if (!vigentes.length) throw new FuenteInvalida('CriptoYa: ningún exchange con precio');
    const fecha = masNuevo > 0 ? new Date(masNuevo * 1000).toISOString() : '';
    const cotizacion = new Cotizacion(mediana(vigentes.map((e) => Number(e.bid))), mediana(vigentes.map((e) => Number(e.ask))), fecha);
    return { cotizacion, exchanges: vigentes.length, obtenido };
  },
};

export function mediana(valores) {
  const ordenados = [...valores].sort((a, b) => a - b);
  const medio = Math.floor(ordenados.length / 2);
  return ordenados.length % 2 === 1 ? ordenados[medio] : (ordenados[medio - 1] + ordenados[medio]) / 2;
}

function json(texto) {
  try {
    return JSON.parse(texto);
  } catch (e) {
    throw new FuenteInvalida('JSON inesperado: ' + e.message);
  }
}

/** Las cotizaciones de una lista de DolarApi, por el valor de [clave] ("casa" o "moneda"). */
function porClave(lista, clave) {
  if (!Array.isArray(lista)) throw new FuenteInvalida('DolarApi: se esperaba una lista');
  const resultado = {};
  for (const item of lista) {
    const venta = Number(item?.venta);
    if (typeof item?.[clave] !== 'string') throw new FuenteInvalida('DolarApi: falta ' + clave);
    if (!(venta > 0)) throw new FuenteInvalida('Venta inválida: ' + item.venta);
    resultado[item[clave]] = new Cotizacion(Number(item.compra), venta, String(item.fechaActualizacion ?? ''));
  }
  return resultado;
}

async function pedir(url) {
  const corte = new AbortController();
  const espera = setTimeout(() => corte.abort(), ESPERA_MS);
  let respuesta;
  try {
    respuesta = await fetch(url, { cache: 'no-store', signal: corte.signal, headers: { Accept: 'application/json' } });
  } catch (e) {
    throw new SinConexion(e.message);
  } finally {
    clearTimeout(espera);
  }
  if (!respuesta.ok) throw new FuenteInvalida(`HTTP ${respuesta.status} en ${url}`);
  try {
    return await respuesta.text();
  } catch (e) {
    throw new SinConexion(e.message);
  }
}

// ---- Lo guardado en el dispositivo ----

const CLAVES = {
  DOLARES: 'dolares', OFICIALES: 'oficiales', ARGENTINA_OBTENIDO: 'argentina_obtenido',
  MUNDO: 'mundo', CRIPTO: 'cripto_', OBTENIDO: '_obtenido', MONEDAS: 'monedas', CASA: 'casa', VALOR: 'valor',
  INSTALAR_OCULTO: 'instalar_oculto',
};

/**
 * Las últimas cotizaciones (tal como llegaron), las monedas en pantalla, el dólar y el valor elegidos.
 * Los montos que se escriben no se guardan.
 */
export class Almacen {
  constructor(almacenamiento = globalThis.localStorage) {
    this.datos = almacenamiento;
  }

  cargarArgentina() {
    const dolares = this.leerTexto(CLAVES.DOLARES);
    const oficiales = this.leerTexto(CLAVES.OFICIALES);
    if (dolares === null || oficiales === null) return null;
    return this.intentar(() => Fuente.leerArgentina(dolares, oficiales, Number(this.leerTexto(CLAVES.ARGENTINA_OBTENIDO)) || 0));
  }

  guardarArgentina(respuesta, obtenido) {
    this.escribir(CLAVES.DOLARES, respuesta.dolares);
    this.escribir(CLAVES.OFICIALES, respuesta.oficiales);
    this.escribir(CLAVES.ARGENTINA_OBTENIDO, String(obtenido));
  }

  cargarMundo() {
    return this.cargar(CLAVES.MUNDO, (texto, obtenido) => Fuente.leerMundo(texto, obtenido));
  }

  guardarMundo(texto, obtenido) {
    this.guardar(CLAVES.MUNDO, texto, obtenido);
  }

  cargarCripto(codigo) {
    return this.cargar(CLAVES.CRIPTO + codigo, (texto, obtenido) => Fuente.leerCripto(texto, obtenido));
  }

  guardarCripto(codigo, texto, obtenido) {
    this.guardar(CLAVES.CRIPTO + codigo, texto, obtenido);
  }

  /** Las monedas en pantalla; si no hay al menos [MINIMO] válidas, las de siempre. */
  get monedas() {
    const lista = (this.leerTexto(CLAVES.MONEDAS) ?? '').split(',').map(buscar).filter(Boolean);
    const unicas = [...new Set(lista)].slice(0, MAXIMO);
    return unicas.length >= MINIMO ? unicas : POR_DEFECTO;
  }

  set monedas(lista) {
    this.escribir(CLAVES.MONEDAS, lista.map((m) => m.codigo).join(','));
  }

  get casa() {
    return this.leerTexto(CLAVES.CASA) ?? 'oficial';
  }

  set casa(nueva) {
    this.escribir(CLAVES.CASA, nueva);
  }

  get valor() {
    const guardado = this.leerTexto(CLAVES.VALOR);
    return Object.values(Valor).includes(guardado) ? guardado : Valor.PROMEDIO;
  }

  set valor(nuevo) {
    this.escribir(CLAVES.VALOR, nuevo);
  }

  /** Se tocó "Ahora no" en la invitación a instalar: queda solo el enlace de abajo. */
  get instalarOculto() {
    return this.leerTexto(CLAVES.INSTALAR_OCULTO) === '1';
  }

  set instalarOculto(oculto) {
    this.escribir(CLAVES.INSTALAR_OCULTO, oculto ? '1' : '0');
  }

  cargar(clave, lectura) {
    const texto = this.leerTexto(clave);
    if (texto === null) return null;
    return this.intentar(() => lectura(texto, Number(this.leerTexto(clave + CLAVES.OBTENIDO)) || 0));
  }

  guardar(clave, texto, obtenido) {
    this.escribir(clave, texto);
    this.escribir(clave + CLAVES.OBTENIDO, String(obtenido));
  }

  intentar(lectura) {
    try {
      return lectura();
    } catch {
      return null;
    }
  }

  // Safari puede negar el almacenamiento (por ejemplo, sin espacio): la app sigue, sin guardar.
  leerTexto(clave) {
    try {
      return this.datos?.getItem(clave) ?? null;
    } catch {
      return null;
    }
  }

  escribir(clave, texto) {
    try {
      this.datos?.setItem(clave, texto);
    } catch {
      // Sin lugar para guardar: la próxima vez se vuelve a descargar.
    }
  }
}

// ---- Actualización ----

/** Los nombres con que se mencionan las fuentes en la pantalla. */
export const NOMBRES_FUENTES = { DOLARAPI: 'DolarApi', EXCHANGERATE: 'ExchangeRate-API', CRIPTOYA: 'CriptoYa' };

/**
 * Descarga solo las cotizaciones que necesitan las monedas en pantalla y guarda las nuevas.
 * Devuelve { cotizaciones, problemas }, con cada problema { fuente, sinConexion, guardadaDel }.
 */
export async function actualizar(almacen, monedas, actuales, ahora) {
  const origenes = new Set(monedas.map((m) => m.origen));
  const intentar = async (fuente, guardadaDel, descarga) => {
    try {
      return { dato: await descarga() };
    } catch (e) {
      if (e instanceof SinConexion) return { problema: { fuente, sinConexion: true, guardadaDel } };
      if (e instanceof FuenteInvalida) return { problema: { fuente, sinConexion: false, guardadaDel } };
      throw e;
    }
  };
  const nada = Promise.resolve({});

  // El dólar hace falta también para las monedas del resto del mundo.
  const argentina = origenes.has(Origen.DOLAR) || origenes.has(Origen.OFICIAL) || origenes.has(Origen.MUNDO)
    ? intentar(NOMBRES_FUENTES.DOLARAPI, actuales.argentina?.obtenido ?? null, async () => {
      const respuesta = await Fuente.descargarArgentina();
      const leida = Fuente.leerArgentina(respuesta.dolares, respuesta.oficiales, ahora);
      almacen.guardarArgentina(respuesta, ahora);
      return leida;
    })
    : nada;

  // ExchangeRate-API actualiza una vez por día y avisa cuándo: hasta entonces no se vuelve a pedir.
  const mundo = origenes.has(Origen.MUNDO) && (!actuales.mundo || ahora >= actuales.mundo.proxima)
    ? intentar(NOMBRES_FUENTES.EXCHANGERATE, actuales.mundo?.obtenido ?? null, async () => {
      const texto = await Fuente.descargarMundo();
      const leido = Fuente.leerMundo(texto, ahora);
      almacen.guardarMundo(texto, ahora);
      return leido;
    })
    : nada;

  const criptos = monedas.filter((m) => m.origen === Origen.CRIPTO).map((m) =>
    intentar(NOMBRES_FUENTES.CRIPTOYA, actuales.criptos[m.codigo]?.obtenido ?? null, async () => {
      const texto = await Fuente.descargarCripto(m.codigo);
      const leida = Fuente.leerCripto(texto, ahora);
      almacen.guardarCripto(m.codigo, texto, ahora);
      return leida;
    }).then((r) => ({ ...r, codigo: m.codigo })));

  // Las tres fuentes se piden a la vez; los problemas quedan en el orden de las fuentes.
  const [rArgentina, rMundo, ...rCriptos] = await Promise.all([argentina, mundo, ...criptos]);
  const problemas = [rArgentina, rMundo, ...rCriptos].map((r) => r.problema).filter(Boolean);
  const nuevasCriptos = { ...actuales.criptos };
  for (const r of rCriptos) if (r.dato) nuevasCriptos[r.codigo] = r.dato;
  return {
    cotizaciones: new Cotizaciones(rArgentina.dato ?? actuales.argentina, rMundo.dato ?? actuales.mundo, nuevasCriptos),
    problemas,
  };
}
