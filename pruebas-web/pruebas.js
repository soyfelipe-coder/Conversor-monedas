// Pruebas de la versión web (docs/): la lógica y la pantalla, en Chromium con Playwright,
// con un servidor local y las tres fuentes simuladas con las mismas muestras que las pruebas de Android.
// Correr con: node pruebas-web/pruebas.js
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');

const DOCS = path.join(__dirname, '..', 'docs');
const ZONA = 'America/Argentina/Buenos_Aires';

// ---- Muestras (las mismas de app/src/test/.../Muestras.kt) ----

const DOLARES = JSON.stringify([
  { moneda: 'USD', casa: 'oficial', nombre: 'Oficial', compra: 1595, venta: 1645, fechaActualizacion: '2026-12-04T18:55:00.000Z' },
  { moneda: 'USD', casa: 'blue', nombre: 'Blue', compra: 1640, venta: 1660, fechaActualizacion: '2026-12-08T16:06:00.000Z' },
  { moneda: 'USD', casa: 'bolsa', nombre: 'Bolsa', compra: 1612.5, venta: 1662.9, fechaActualizacion: '2026-12-08T16:06:00.000Z' },
  { moneda: 'USD', casa: 'tarjeta', nombre: 'Tarjeta', compra: 2073.5, venta: 2138.5, fechaActualizacion: '2026-12-04T18:55:00.000Z' },
]);
const OFICIALES = JSON.stringify([
  { moneda: 'USD', casa: 'oficial', compra: 1595, venta: 1645, fechaActualizacion: '2026-12-08T17:59:00.000Z' },
  { moneda: 'EUR', casa: 'oficial', compra: 1743.5392, venta: 1757.3261, fechaActualizacion: '2026-12-08T17:59:00.000Z' },
  { moneda: 'BRL', casa: 'oficial', compra: 280.5075, venta: 280.6515, fechaActualizacion: '2026-12-08T12:57:00.000Z' },
  { moneda: 'CLP', casa: 'oficial', compra: 1.5765, venta: 1.5765, fechaActualizacion: '2026-12-08T18:00:00.000Z' },
  { moneda: 'UYU', casa: 'oficial', compra: 39.2848, venta: 39.2851, fechaActualizacion: '2026-12-08T17:59:00.000Z' },
]);
// La próxima actualización está lejos, para que las pruebas no dependan de la fecha.
const MUNDO = JSON.stringify({
  result: 'success', time_last_update_unix: 1796774552, time_next_update_unix: 4102444800, base_code: 'USD',
  rates: { USD: 1, ARS: 1619.0835, EUR: 0.920685, MXN: 19.880888, PYG: 6313.532553 },
});
// Tres exchanges vigentes, uno con precios de hace más de un día y otro sin precio, que no se usan.
const CRIPTO_BTC = JSON.stringify({
  ripio: { ask: 84000000, totalAsk: 84000000, bid: 80000000, totalBid: 80000000, time: 1796784000 },
  lemoncash: { ask: 84200000, totalAsk: 84500000, bid: 81500000, totalBid: 81200000, time: 1796784010 },
  belo: { ask: 84100000, totalAsk: 84100000, bid: 81000000, totalBid: 81000000, time: 1796784020 },
  viejo: { ask: 1, totalAsk: 1, bid: 1, totalBid: 1, time: 1796000000 },
  sinprecio: { ask: 0, totalAsk: 0, bid: 0, totalBid: 0, time: 1796784020 },
});

const RESPUESTAS = {
  'https://dolarapi.com/v1/dolares': DOLARES,
  'https://dolarapi.com/v1/cotizaciones': OFICIALES,
  'https://open.er-api.com/v6/latest/USD': MUNDO,
  'https://criptoya.com/api/btc/ars/1': CRIPTO_BTC,
};

// ---- Servidor local de docs/ ----

const TIPOS = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.webmanifest': 'application/manifest+json', '.svg': 'image/svg+xml', '.png': 'image/png',
};

function servir() {
  const servidor = http.createServer((pedido, respuesta) => {
    let ruta = decodeURIComponent(new URL(pedido.url, 'http://x').pathname);
    if (ruta.endsWith('/')) ruta += 'index.html';
    const archivo = path.join(DOCS, path.normalize(ruta));
    if (!archivo.startsWith(DOCS) || !fs.existsSync(archivo)) {
      respuesta.writeHead(404).end();
      return;
    }
    respuesta.writeHead(200, { 'Content-Type': TIPOS[path.extname(archivo)] ?? 'application/octet-stream' });
    fs.createReadStream(archivo).pipe(respuesta);
  });
  return new Promise((listo) => servidor.listen(0, '127.0.0.1', () => listo(servidor)));
}

// ---- Ayudas ----

let navegador;
let base;

/** Un contexto nuevo (sin nada guardado) con las fuentes simuladas; [pedidos] cuenta los de cada dirección. */
async function contexto({ conServiceWorker = false, sinConexion = false, opciones = {} } = {}) {
  const ctx = await navegador.newContext({
    locale: 'es-AR', timezoneId: ZONA, serviceWorkers: conServiceWorker ? 'allow' : 'block', ...opciones,
  });
  ctx.pedidos = {};
  ctx.sinConexion = sinConexion;
  for (const [url, cuerpo] of Object.entries(RESPUESTAS)) {
    await ctx.route(url, (ruta) => {
      ctx.pedidos[url] = (ctx.pedidos[url] ?? 0) + 1;
      if (ctx.sinConexion) return ruta.abort('internetdisconnected');
      return ruta.fulfill({ status: 200, contentType: 'application/json', headers: { 'Access-Control-Allow-Origin': '*' }, body: cuerpo });
    });
  }
  // Nada sale a internet de verdad.
  await ctx.route((url) => !url.href.startsWith(base) && !RESPUESTAS[url.href], (ruta) => ruta.abort('internetdisconnected'));
  return ctx;
}

async function abrir(ctx) {
  const pagina = await ctx.newPage();
  const errores = [];
  pagina.on('pageerror', (e) => errores.push(e.message));
  pagina.errores = errores;
  await pagina.goto(base);
  return pagina;
}

async function esperar(condicion, descripcion = 'la condición') {
  const limite = Date.now() + 8000;
  for (;;) {
    if (await condicion()) return;
    if (Date.now() > limite) throw new Error('No se cumplió a tiempo: ' + descripcion);
    await new Promise((r) => setTimeout(r, 25));
  }
}

const texto = (pagina, selector) => pagina.locator(selector).first().textContent();
const valor = (pagina, codigo) => texto(pagina, `#filas-cotizacion .fila[data-codigo="${codigo}"] .fila-valor`);
const detalle = (pagina, codigo) => texto(pagina, `#filas-cotizacion .fila[data-codigo="${codigo}"] .fila-detalle`);
const monto = (pagina, codigo) => pagina.locator('#monto-' + codigo);
const leerMonto = (pagina, codigo) => monto(pagina, codigo).inputValue();
const estado = (pagina) => texto(pagina, '#estado');
const monedas = (pagina) => pagina.locator('#monedas .tarjeta').evaluateAll((ts) => ts.map((t) => t.dataset.codigo));
const filas = (pagina) => pagina.locator('#filas-cotizacion .fila').evaluateAll((fs) => fs.map((f) => f.dataset.codigo));
const visible = (pagina, selector) => pagina.locator(selector).first().isVisible();

async function agregar(pagina, busqueda, codigo) {
  await pagina.click('#agregar');
  assert.ok(await pagina.locator('#dialogo-agregar').evaluate((d) => d.open));
  await pagina.fill('#buscador', busqueda);
  await pagina.click(`#lista button[data-codigo="${codigo}"]`);
  assert.equal(await pagina.locator('#dialogo-agregar').evaluate((d) => d.open), false);
}

// ---- Pruebas ----

const pruebas = [];
const prueba = (nombre, fn) => pruebas.push({ nombre, fn });

prueba('lógica: formato, catálogo, cotizaciones y fuentes', async () => {
  const ctx = await contexto();
  const pagina = await abrir(ctx);
  const fallas = await pagina.evaluate(async ([dolares, oficiales, mundo, btc]) => {
    const L = await import('./logica.js');
    const fallas = [];
    const igual = (obtenido, esperado, que) => { if (obtenido !== esperado) fallas.push(`${que}: ${JSON.stringify(obtenido)} en vez de ${JSON.stringify(esperado)}`); };
    const cerca = (obtenido, esperado, que, margen = 1e-9) => { if (!(Math.abs(obtenido - esperado) <= margen)) fallas.push(`${que}: ${obtenido} en vez de ${esperado}`); };
    const falla = (fn, que) => { try { fn(); fallas.push(`${que}: no falló`); } catch (e) { if (!(e instanceof L.FuenteInvalida)) fallas.push(`${que}: ${e}`); } };

    // Formato
    igual(L.mostrar(1660), '1.660,00', 'mostrar 1660');
    igual(L.mostrar(0.6024), '0,60', 'mostrar 0,6024');
    igual(L.mostrar(1234567.885), '1.234.567,89', 'mostrar con redondeo');
    igual(L.pesos(280.6515), '$ 280,65', 'pesos');
    igual(L.mostrar(0.000019624470018, 8), '0,00001962', 'mostrar bitcoin');
    igual(L.mostrar(1.5, 8), '1,50', 'mostrar 1,5 con 8 decimales');
    igual(L.mostrar(0.0612), '0,061', 'mostrar menor que 1');
    igual(L.pesos(0.0000391), '$ 0,000039', 'pesos chicos');
    igual(L.mostrar(1e22), '10.000.000.000.000.000.000.000,00', 'mostrar enorme');
    igual(L.editable(1660), '1660', 'editable 1660');
    igual(L.editable(1660.5), '1660,5', 'editable 1660,5');
    igual(L.editable(0.6024), '0,6', 'editable 0,6');
    igual(L.editable(0.000019624470018, 8), '0,00001962', 'editable bitcoin');
    igual(L.leer('1.660,50'), 1660.5, 'leer con miles');
    igual(L.leer('1660,5'), 1660.5, 'leer sin miles');
    igual(L.leer('0,'), 0, 'leer 0,');
    igual(L.leer(''), null, 'leer vacío');
    igual(L.normalizar('12.5'), '12,5', 'normalizar punto');
    igual(L.normalizar('12,5,'), '12,5', 'normalizar dos comas');
    igual(L.normalizar('12,555'), '12,55', 'normalizar decimales');
    igual(L.normalizar('0.000123456', 8), '0,00012345', 'normalizar 8 decimales');
    igual(L.normalizar(','), '0,', 'normalizar coma sola');
    igual(L.normalizar('1a0-0'), '100', 'normalizar letras');
    igual(L.normalizar('1234567890123456'), '123456789012345', 'normalizar 15 enteros');
    igual(L.diaYHora('2026-12-08T16:06:00.000Z'), '08/12 13:06', 'día y hora');
    igual(L.diaYHora('no es una fecha'), '', 'día y hora inválida');
    igual(L.hora(1796745960000), '13:06', 'hora');

    // Catálogo
    const codigos = L.TODAS.map((m) => m.codigo);
    igual(new Set(codigos).size, codigos.length, 'códigos únicos');
    igual(L.MUNDO.length, 147, 'monedas del mundo');
    igual(L.POR_DEFECTO.map((m) => m.codigo).join(), 'ARS,BRL,USD', 'por defecto');
    igual(L.buscar('BTC').origen, L.Origen.CRIPTO, 'buscar BTC');
    igual(L.buscar('XYZ'), null, 'buscar inexistente');
    igual(L.nombre(L.buscar('MXN')), 'Peso mexicano', 'nombre del sistema');
    igual(L.bandera(L.buscar('BRL')), '🇧🇷', 'bandera');
    igual(L.bandera(L.buscar('XOF')), '🌐', 'bandera de varios países');

    // Cotizaciones
    const c = new L.Cotizaciones(L.Fuente.leerArgentina(dolares, oficiales, 1), L.Fuente.leerMundo(mundo, 2), { BTC: L.Fuente.leerCripto(btc, 3) });
    const pesosPor = (codigo, casa = 'oficial', valor = L.Valor.PROMEDIO) => c.pesosPor(L.buscar(codigo), casa, valor);
    igual(pesosPor('ARS'), 1, 'ARS');
    cerca(pesosPor('USD'), 1620, 'USD');
    cerca(pesosPor('USD', 'blue'), 1650, 'USD blue');
    cerca(pesosPor('EUR'), 1750.43265, 'EUR');
    cerca(pesosPor('EUR', 'oficial', L.Valor.VENTA), 1757.3261, 'EUR venta');
    cerca(pesosPor('BTC'), 82550000, 'BTC', 1e-6);
    cerca(pesosPor('MXN'), 1620 / 19.880888, 'MXN');
    cerca(pesosPor('MXN', 'blue'), 1650 / 19.880888, 'MXN blue');
    cerca(c.convertir(1, L.buscar('BTC'), L.buscar('EUR'), 'oficial', L.Valor.PROMEDIO), 82550000 / 1750.43265, 'BTC a EUR', 1e-6);
    igual(new L.Cotizaciones().pesosPor(L.buscar('MXN'), 'oficial', L.Valor.PROMEDIO), null, 'sin cotización');
    igual(pesosPor('ETH'), null, 'cripto sin cotización');
    igual(c.ultimaObtenida(), 3, 'última obtenida');
    const sinCompra = new L.Cotizacion(NaN, 1645, '');
    igual(sinCompra.valor(L.Valor.PROMEDIO), null, 'promedio sin compra');
    igual(sinCompra.valor(L.Valor.COMPRA), null, 'compra sin compra');
    igual(sinCompra.valor(L.Valor.VENTA), 1645, 'venta sin compra');

    // Fuentes
    const ar = L.Fuente.leerArgentina(dolares, oficiales, 123);
    igual(ar.dolares.blue.venta, 1660, 'blue venta');
    igual(ar.dolares.bolsa.compra, 1612.5, 'MEP compra');
    igual(ar.oficiales.UYU.compra, 39.2848, 'UYU compra');
    const mu = L.Fuente.leerMundo(mundo, 5);
    igual(mu.porDolar.MXN, 19.880888, 'MXN por dólar');
    igual(mu.actualizado, 1796774552000, 'mundo actualizado');
    const cr = L.Fuente.leerCripto(btc, 7);
    igual(cr.exchanges, 3, 'exchanges vigentes');
    igual(cr.cotizacion.compra, 81000000, 'mediana de compra');
    igual(cr.cotizacion.venta, 84100000, 'mediana de venta');
    igual(L.mediana([4, 1, 2, 3]), 2.5, 'mediana par');
    falla(() => L.Fuente.leerArgentina('{"error":"no"}', oficiales, 0), 'JSON inesperado');
    falla(() => L.Fuente.leerArgentina(dolares, '[{"moneda":"EUR","compra":0,"venta":0}]', 0), 'venta en cero');
    falla(() => L.Fuente.leerMundo('{"result":"error","error-type":"unsupported-code"}', 0), 'error de ExchangeRate-API');
    falla(() => L.Fuente.leerCripto('{"ripio":{"ask":0,"bid":0,"time":1}}', 0), 'cripto sin precios');
    return fallas;
  }, [DOLARES, OFICIALES, MUNDO, CRIPTO_BTC]);
  assert.deepEqual(fallas, []);
  await ctx.close();
});

prueba('al escribir en una moneda calcula las otras con el promedio', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
  assert.deepEqual(await monedas(p), ['ARS', 'BRL', 'USD']);
  assert.match(await estado(p), /^Cotizaciones al día/);
  assert.equal(await texto(p, '#titulo-cotizacion'), 'Cotización (promedio)');
  assert.equal(await valor(p, 'BRL'), '$ 280,58');
  assert.equal(await detalle(p, 'USD'), 'Compra $ 1.595,00 · Venta $ 1.645,00 · 04/12 15:55');

  await monto(p, 'ARS').fill('1620');
  assert.equal(await leerMonto(p, 'USD'), '1,00');
  assert.equal(await leerMonto(p, 'BRL'), '5,77');

  // Con otro dólar se recalcula desde los pesos escritos.
  await p.check('input[name=casa][value=blue]');
  assert.equal(await texto(p, '#monedas .tarjeta[data-codigo=USD] .nombre'), 'Dólar blue');
  assert.equal(await leerMonto(p, 'USD'), '0,98');
  assert.equal(await leerMonto(p, 'ARS'), '1.620,00');

  // Al pasar a dólares, el punto se toma como coma decimal y los pesos quedan con separador de miles.
  await monto(p, 'USD').fill('100.5');
  assert.equal(await leerMonto(p, 'USD'), '100,5');
  assert.equal(await leerMonto(p, 'ARS'), '165.825,00');
  assert.equal(await leerMonto(p, 'BRL'), '591,01');

  // Al salir del campo queda con separador; al volver, para editar.
  await monto(p, 'USD').press('Enter');
  assert.equal(await leerMonto(p, 'USD'), '100,50');
  await monto(p, 'USD').focus();
  assert.equal(await leerMonto(p, 'USD'), '100,5');

  // Borrar el monto vacía las otras.
  await monto(p, 'USD').fill('');
  assert.equal(await leerMonto(p, 'ARS'), '');
  assert.deepEqual(p.errores, []);
  await ctx.close();
});

prueba('el valor se puede cambiar a venta o compra y se recuerda', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
  await monto(p, 'ARS').fill('1620');

  await p.check('input[name=valor][value=venta]');
  assert.equal(await texto(p, '#titulo-cotizacion'), 'Cotización (venta)');
  assert.equal(await valor(p, 'USD'), '$ 1.645,00');
  assert.equal(await leerMonto(p, 'USD'), '0,98');
  assert.equal(await leerMonto(p, 'BRL'), '5,77');

  await p.check('input[name=valor][value=compra]');
  assert.equal(await valor(p, 'USD'), '$ 1.595,00');
  assert.equal(await leerMonto(p, 'USD'), '1,02');
  assert.equal(await leerMonto(p, 'BRL'), '5,78');

  // La próxima vez que se abre, sigue con compra.
  const otra = await abrir(ctx);
  assert.ok(await otra.isChecked('input[name=valor][value=compra]'));
  assert.equal(await texto(otra, '#titulo-cotizacion'), 'Cotización (compra)');
  await ctx.close();
});

prueba('sin conexión usa la última cotización y lo avisa', async () => {
  const ctx = await contexto();
  const primera = await abrir(ctx);
  await esperar(async () => (await valor(primera, 'USD')) === '$ 1.620,00', 'el dólar');
  await primera.close();

  ctx.sinConexion = true;
  const p = await abrir(ctx);
  await esperar(async () => (await estado(p)).startsWith('Sin conexión'), 'el aviso');
  assert.match(await estado(p), /Se usa la última cotización, del \d\d\/\d\d \d\d:\d\d\./);
  assert.ok(await p.locator('#fila-estado').evaluate((f) => f.classList.contains('aviso')));
  assert.equal(await valor(p, 'USD'), '$ 1.620,00');
  await monto(p, 'USD').fill('2');
  assert.equal(await leerMonto(p, 'ARS'), '3.240,00');

  // Cuando vuelve la conexión, Actualizar trae las nuevas.
  ctx.sinConexion = false;
  await p.click('#actualizar');
  await esperar(async () => (await estado(p)).startsWith('Cotizaciones al día'), 'al día');
  await ctx.close();
});

prueba('sin conexión ni cotización guardada lo explica', async () => {
  const ctx = await contexto({ sinConexion: true });
  const p = await abrir(ctx);
  await esperar(async () => (await estado(p)).startsWith('Sin conexión y todavía'), 'el aviso');
  assert.equal(await valor(p, 'USD'), 'Sin dato');
  await monto(p, 'ARS').fill('100');
  assert.equal(await leerMonto(p, 'USD'), '');
  await ctx.close();
});

prueba('se agregan y se quitan monedas, de dos a cinco', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
  assert.ok(await visible(p, '#agregar'));
  assert.ok(await visible(p, '#monedas .tarjeta[data-codigo=BRL] .quitar'));
  assert.equal(await p.getAttribute('#monedas .tarjeta[data-codigo=BRL] .quitar', 'aria-label'), 'Quitar Real brasileño');

  // Con dos monedas ya no se puede quitar ninguna.
  await p.click('#monedas .tarjeta[data-codigo=BRL] .quitar');
  assert.deepEqual(await monedas(p), ['ARS', 'USD']);
  assert.equal(await visible(p, '#monedas .tarjeta[data-codigo=ARS] .quitar'), false);
  assert.equal(await visible(p, '#monedas .tarjeta[data-codigo=USD] .quitar'), false);
  assert.deepEqual(await filas(p), ['USD']);

  await monto(p, 'ARS').fill('1620');
  await agregar(p, 'euro', 'EUR');
  await agregar(p, 'méxi', 'MXN');
  await agregar(p, 'bitc', 'BTC');
  assert.deepEqual(await monedas(p), ['ARS', 'USD', 'EUR', 'MXN', 'BTC']);

  // Con cinco, no se pueden agregar más.
  assert.equal(await visible(p, '#agregar'), false);
  assert.ok(await visible(p, '#monedas .tarjeta[data-codigo=EUR] .quitar'));

  // Euro oficial de DolarApi, peso mexicano con el dólar oficial y bitcoin con la mediana de CriptoYa.
  await esperar(async () => (await leerMonto(p, 'BTC')) === '0,00001962', 'el bitcoin');
  assert.equal(await leerMonto(p, 'EUR'), '0,93');
  assert.equal(await leerMonto(p, 'MXN'), '19,88');
  assert.equal(await valor(p, 'EUR'), '$ 1.750,43');
  assert.equal(await valor(p, 'BTC'), '$ 82.550.000,00');
  assert.equal(await detalle(p, 'MXN'), '1 US$ = 19,88 MXN · con el dólar oficial · 08/12 21:02');
  assert.equal(await detalle(p, 'BTC'), 'Compra $ 81.000.000,00 · Venta $ 84.100.000,00 · mediana de 3 exchanges · 08/12 23:40');
  await esperar(async () => (await estado(p)).startsWith('Cotizaciones al día'), 'al día');

  // Se escribe en bitcoin con hasta ocho decimales.
  await monto(p, 'BTC').fill('0.000123456');
  assert.equal(await leerMonto(p, 'BTC'), '0,00012345');

  // Al volver a abrir, están las mismas monedas en el mismo orden, con lo guardado.
  ctx.sinConexion = true;
  const otra = await abrir(ctx);
  assert.deepEqual(await monedas(otra), ['ARS', 'USD', 'EUR', 'MXN', 'BTC']);
  assert.equal(await valor(otra, 'BTC'), '$ 82.550.000,00');
  assert.deepEqual(p.errores, []);
  await ctx.close();
});

prueba('la lista para agregar no muestra las que ya están y busca sin tildes', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  await p.click('#agregar');
  const codigos = await p.locator('#lista button').evaluateAll((bs) => bs.map((b) => b.dataset.codigo));
  assert.equal(codigos.length, 164 - 3);
  assert.ok(!codigos.includes('USD'));
  assert.ok(codigos.includes('EUR') && codigos.includes('BTC') && codigos.includes('JPY'));
  assert.deepEqual(await p.locator('#lista .grupo').allTextContents(),
    ['En Argentina · DolarApi', 'Cripto · CriptoYa', 'Resto del mundo · una actualización por día']);

  await p.fill('#buscador', 'yen');
  assert.equal(await p.locator('#lista button').first().getAttribute('data-codigo'), 'JPY');
  await p.fill('#buscador', 'cop');
  assert.ok((await p.locator('#lista button').evaluateAll((bs) => bs.map((b) => b.dataset.codigo))).includes('COP'));
  await p.fill('#buscador', 'franco suizo');
  assert.deepEqual(await p.locator('#lista button').evaluateAll((bs) => bs.map((b) => b.dataset.codigo)), ['CHF']);

  // Cancelar cierra sin agregar.
  await p.click('#dialogo-agregar .acciones button');
  assert.equal(await p.locator('#dialogo-agregar').evaluate((d) => d.open), false);
  assert.deepEqual(await monedas(p), ['ARS', 'BRL', 'USD']);
  await ctx.close();
});

prueba('solo se pide lo que hace falta', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
  // Sin monedas del resto del mundo ni cripto, no se pide a ExchangeRate-API ni a CriptoYa.
  assert.equal(ctx.pedidos['https://open.er-api.com/v6/latest/USD'], undefined);
  assert.equal(ctx.pedidos['https://criptoya.com/api/btc/ars/1'], undefined);

  await agregar(p, 'mexi', 'MXN');
  await esperar(async () => (await valor(p, 'MXN')) !== 'Sin dato', 'el peso mexicano');
  assert.equal(ctx.pedidos['https://open.er-api.com/v6/latest/USD'], 1);

  // ExchangeRate-API avisa cuándo actualiza: hasta entonces se usa lo guardado.
  const otra = await abrir(ctx);
  await esperar(async () => (await estado(otra)).startsWith('Cotizaciones al día'), 'al día');
  assert.equal(await valor(otra, 'MXN'), '$ 81,49');
  assert.equal(ctx.pedidos['https://open.er-api.com/v6/latest/USD'], 1);
  await ctx.close();
});

prueba('el selector del dólar solo aparece si se usa', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  assert.ok(await visible(p, '#selector-dolar'));
  await p.click('#monedas .tarjeta[data-codigo=USD] .quitar');
  assert.equal(await visible(p, '#selector-dolar'), false);
  assert.equal(await visible(p, '#etiqueta-dolar'), false);
  // Las monedas del resto del mundo se calculan con el dólar elegido.
  await agregar(p, 'mexi', 'MXN');
  assert.ok(await visible(p, '#selector-dolar'));
  await ctx.close();
});

prueba('abre sin conexión una vez guardada (service worker)', async () => {
  const ctx = await contexto({ conServiceWorker: true });
  const p = await abrir(ctx);
  await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
  await p.evaluate(() => navigator.serviceWorker.ready);
  const version = fs.readFileSync(path.join(DOCS, 'sw.js'), 'utf8').match(/const VERSION = '([^']+)'/)[1];
  await esperar(() => p.evaluate(async (v) => (await (await caches.open(v)).keys()).length === 10, version), 'la app guardada');

  await ctx.setOffline(true);
  ctx.sinConexion = true;
  await p.reload();
  await esperar(async () => (await estado(p)).startsWith('Sin conexión.'), 'el aviso');
  assert.equal(await valor(p, 'USD'), '$ 1.620,00');
  await monto(p, 'ARS').fill('3240');
  assert.equal(await leerMonto(p, 'USD'), '2,00');
  assert.deepEqual(p.errores, []);
  await ctx.close();
});

// Safari del iPad con iPadOS 17 se presenta como una Mac con pantalla táctil.
const SAFARI_IPAD = {
  userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15',
  viewport: { width: 820, height: 1180 }, hasTouch: true,
};
const tactil = () => Object.defineProperty(Navigator.prototype, 'maxTouchPoints', { get: () => 5 });

prueba('en el iPad invita a instalar y explica los pasos', async () => {
  const ctx = await contexto({ opciones: SAFARI_IPAD });
  await ctx.addInitScript(tactil);
  const p = await abrir(ctx);
  assert.ok(await visible(p, '#instalar'));
  assert.ok(await visible(p, '#instalar-enlace'));

  await p.click('#instalar-boton');
  assert.ok(await p.locator('#dialogo-instalar').evaluate((d) => d.open));
  assert.equal(await texto(p, '#titulo-instalar'), 'Instalar en el iPad');
  assert.equal(await texto(p, '#donde-compartir'), 'arriba a la derecha de Safari');
  assert.deepEqual((await p.locator('.pasos li').allTextContents()).map((t) => t.replace(/\s+/g, ' ').trim()), [
    'Tocá Compartir, arriba a la derecha de Safari.',
    'Elegí Agregar a pantalla de inicio. Si no la ves, bajá en la lista.',
    'Tocá Agregar. El Conversor queda en la pantalla de inicio, con su ícono.',
  ]);
  await p.click('#dialogo-instalar .acciones button');
  assert.equal(await p.locator('#dialogo-instalar').evaluate((d) => d.open), false);

  // "Ahora no" la oculta y se recuerda; queda el enlace de abajo.
  await p.click('#instalar-cerrar');
  assert.equal(await visible(p, '#instalar'), false);
  const otra = await abrir(ctx);
  assert.equal(await visible(otra, '#instalar'), false);
  await otra.click('#instalar-enlace');
  assert.ok(await otra.locator('#dialogo-instalar').evaluate((d) => d.open));
  await ctx.close();
});

prueba('en el iPhone el botón Compartir está abajo', async () => {
  const { devices } = require('playwright');
  const ctx = await contexto({ opciones: { ...devices['iPhone 13'], deviceScaleFactor: 1 } });
  const p = await abrir(ctx);
  await p.click('#instalar-boton');
  assert.equal(await texto(p, '#titulo-instalar'), 'Instalar en el iPhone');
  assert.equal(await texto(p, '#donde-compartir'), 'en la barra de abajo de Safari');
  await ctx.close();
});

prueba('ya instalada no invita a instalar', async () => {
  const ctx = await contexto({ opciones: SAFARI_IPAD });
  await ctx.addInitScript(() => {
    Object.defineProperty(Navigator.prototype, 'maxTouchPoints', { get: () => 5 });
    Object.defineProperty(Navigator.prototype, 'standalone', { get: () => true });
  });
  const p = await abrir(ctx);
  assert.equal(await visible(p, '#instalar'), false);
  assert.equal(await visible(p, '#instalar-enlace'), false);
  await ctx.close();
});

prueba('en la compu invita solo si el navegador ofrece instalar, y usa su aviso', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  // Una Mac sin pantalla táctil no es un iPad.
  assert.equal(await visible(p, '#instalar'), false);
  assert.equal(await visible(p, '#instalar-enlace'), false);
  await p.evaluate(() => {
    const evento = new Event('beforeinstallprompt', { cancelable: true });
    window.avisos = 0;
    evento.prompt = () => { window.avisos++; };
    evento.userChoice = Promise.resolve({ outcome: 'accepted' });
    window.dispatchEvent(evento);
  });
  assert.ok(await visible(p, '#instalar'));
  await p.click('#instalar-boton');
  assert.equal(await p.evaluate(() => window.avisos), 1);
  assert.equal(await p.locator('#dialogo-instalar').evaluate((d) => d.open), false);
  await esperar(async () => !(await visible(p, '#instalar')), 'que se oculte');
  await ctx.close();
});

prueba('enlace a ExchangeRate-API, como pide para su uso gratis', async () => {
  const ctx = await contexto();
  const p = await abrir(ctx);
  const enlace = p.locator('.nota a');
  assert.equal(await enlace.textContent(), 'Rates By Exchange Rate API');
  assert.equal(await enlace.getAttribute('href'), 'https://www.exchangerate-api.com');
  await ctx.close();
});

prueba('capturas en iPad, claro y oscuro', async () => {
  const { devices } = require('playwright');
  for (const [nombre, opciones] of [
    ['ipad-claro', { ...SAFARI_IPAD, colorScheme: 'light' }],
    ['ipad-oscuro-horizontal', { ...devices['iPad (gen 7) landscape'], deviceScaleFactor: 1, colorScheme: 'dark' }],
  ]) {
    const ctx = await contexto({ opciones });
    await ctx.addInitScript(tactil);
    const p = await abrir(ctx);
    await esperar(async () => (await valor(p, 'USD')) === '$ 1.620,00', 'el dólar');
    await agregar(p, 'bitc', 'BTC');
    await esperar(async () => (await valor(p, 'BTC')) !== 'Sin dato', 'el bitcoin');
    await monto(p, 'ARS').fill('100000');
    await p.locator('#monto-ARS').blur();
    const carpeta = process.env.CAPTURAS;
    if (carpeta) {
      await p.screenshot({ path: path.join(carpeta, nombre + '.png'), fullPage: true });
      await p.click('#agregar');
      await p.fill('#buscador', 'peso');
      await p.screenshot({ path: path.join(carpeta, nombre + '-agregar.png') });
      await p.click('#dialogo-agregar .acciones button');
      if (await visible(p, '#instalar-boton')) {
        await p.click('#instalar-boton');
        await p.screenshot({ path: path.join(carpeta, nombre + '-instalar.png') });
      }
    }
    await ctx.close();
  }
});

(async () => {
  const servidor = await servir();
  base = `http://127.0.0.1:${servidor.address().port}/`;
  navegador = await chromium.launch();
  let fallidas = 0;
  for (const { nombre, fn } of pruebas) {
    try {
      await fn();
      console.log('✓ ' + nombre);
    } catch (e) {
      fallidas++;
      console.log('✗ ' + nombre + '\n  ' + (e.stack ?? e).toString().split('\n').slice(0, 6).join('\n  '));
    }
  }
  await navegador.close();
  servidor.close();
  console.log(`${pruebas.length - fallidas} de ${pruebas.length} pruebas pasaron`);
  process.exit(fallidas ? 1 : 0);
})();
