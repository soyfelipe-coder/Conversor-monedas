// La pantalla de la versión web: igual que MainActivity de Android.
import {
  Almacen, Cotizaciones, LOCALE, MAXIMO, MINIMO, Origen, TODAS, Valor,
  actualizar, bandera, buscar, diaYHora, editable, hora, leer, mostrar, nombre, normalizar, pesos,
} from './logica.js';

/** Cada cuánto se actualizan las cotizaciones mientras la app está a la vista. */
const INTERVALO_MS = 60_000;

/** Las casas de DolarApi que se pueden elegir, con el nombre que va después de "Dólar". */
const CASAS = { oficial: 'oficial', blue: 'blue', bolsa: 'MEP', tarjeta: 'tarjeta' };

const $ = (id) => document.getElementById(id);

const almacen = new Almacen();
/** Las monedas en pantalla, en orden, por código: { moneda, vista, nombre, monto, quitar }. */
const tarjetas = new Map();
let cotizaciones = new Cotizaciones();
let casa = 'oficial';
let valor = Valor.PROMEDIO;
let problemas = [];
let descargando = false;
/** Se agregó una moneda mientras se descargaba: al terminar, se vuelve a descargar. */
let pendiente = false;
/** Cuándo fue la última actualización sin problemas desde que se abrió la app (0 si todavía no hubo). */
let alDia = 0;
/** El código de la moneda donde se escribió por última vez: las otras se calculan a partir de ella. */
let origen = '';
let refresco = null;

function iniciar() {
  casa = elegir('casa', Object.keys(CASAS), almacen.casa, (nueva) => { casa = nueva; almacen.casa = nueva; });
  valor = elegir('valor', Object.values(Valor), almacen.valor, (nuevo) => { valor = nuevo; almacen.valor = nuevo; });
  $('actualizar').addEventListener('click', descargar);
  $('agregar').addEventListener('click', elegirMoneda);
  prepararInstalacion();

  // Las últimas cotizaciones guardadas se muestran al instante; las nuevas llegan enseguida.
  const monedas = almacen.monedas;
  const criptos = {};
  for (const m of monedas) {
    if (m.origen !== Origen.CRIPTO) continue;
    const guardada = almacen.cargarCripto(m.codigo);
    if (guardada) criptos[m.codigo] = guardada;
  }
  cotizaciones = new Cotizaciones(almacen.cargarArgentina(), almacen.cargarMundo(), criptos);
  monedas.forEach(ponerTarjeta);
  origen = monedas[0].codigo;
  mostrarMonedas();
  mostrarCotizaciones();
  mostrarEstado();

  // Se actualiza al abrir y al volver a la app; mientras está en segundo plano, no.
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) clearTimeout(refresco);
    else descargar();
  });
  descargar();

  // Guarda la app en el dispositivo para que abra sin conexión.
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js', { updateViaCache: 'none' }).catch(() => {});
}

// ---- Monedas en pantalla ----

function ponerTarjeta(moneda) {
  const vista = $('plantilla-tarjeta').content.firstElementChild.cloneNode(true);
  const tarjeta = {
    moneda,
    vista,
    nombre: vista.querySelector('.nombre'),
    monto: vista.querySelector('.monto'),
    quitar: vista.querySelector('.quitar'),
  };
  const { monto } = tarjeta;
  vista.dataset.codigo = moneda.codigo;
  vista.querySelector('.bandera').textContent = bandera(moneda);
  vista.querySelector('.codigo').textContent = moneda.codigo;
  monto.id = 'monto-' + moneda.codigo;
  tarjeta.nombre.htmlFor = monto.id;
  tarjeta.nombre.textContent = nombreEnPantalla(moneda);

  monto.addEventListener('input', () => escribir(tarjeta));
  monto.addEventListener('focus', () => alCambiarFoco(tarjeta, true));
  monto.addEventListener('blur', () => alCambiarFoco(tarjeta, false));
  monto.addEventListener('keydown', (e) => { if (e.key === 'Enter') monto.blur(); });
  // Tocar cualquier parte de la tarjeta lleva al campo.
  vista.addEventListener('click', (e) => { if (!e.target.closest('.quitar, .monto, label')) monto.focus(); });
  tarjeta.quitar.setAttribute('aria-label', 'Quitar ' + nombre(moneda));
  tarjeta.quitar.addEventListener('click', () => quitarMoneda(moneda.codigo));

  $('monedas').append(vista);
  tarjetas.set(moneda.codigo, tarjeta);
}

/** La lista para agregar, por grupos (Argentina, cripto, resto del mundo) y con buscador sin tildes. */
function elegirMoneda() {
  const dialogo = $('dialogo-agregar');
  const buscador = $('buscador');
  const orden = new Intl.Collator(LOCALE, { sensitivity: 'base' });
  const disponibles = TODAS.filter((m) => !tarjetas.has(m.codigo)).map((m) => ({ moneda: m, nombre: nombre(m) }));
  const grupos = [
    ['En Argentina · DolarApi', disponibles.filter(({ moneda }) => [Origen.PESO, Origen.DOLAR, Origen.OFICIAL].includes(moneda.origen))],
    ['Cripto · CriptoYa', disponibles.filter(({ moneda }) => moneda.origen === Origen.CRIPTO)],
    ['Resto del mundo · una actualización por día', disponibles.filter(({ moneda }) => moneda.origen === Origen.MUNDO)
      .sort((a, b) => orden.compare(a.nombre, b.nombre))],
  ];

  const filtrar = () => {
    const buscado = sinTildes(buscador.value.trim());
    const filas = [];
    for (const [titulo, monedas] of grupos) {
      const coinciden = monedas.filter(({ moneda, nombre: n }) =>
        !buscado || sinTildes(n).includes(buscado) || sinTildes(moneda.codigo).includes(buscado));
      if (!coinciden.length) continue;
      const grupo = document.createElement('li');
      grupo.className = 'grupo';
      grupo.textContent = titulo;
      filas.push(grupo);
      for (const { moneda, nombre: n } of coinciden) {
        const fila = document.createElement('li');
        const boton = document.createElement('button');
        boton.type = 'button';
        boton.dataset.codigo = moneda.codigo;
        boton.innerHTML = '<span class="item-bandera" aria-hidden="true"></span><span class="item-nombre"></span><span class="item-codigo"></span>';
        boton.querySelector('.item-bandera').textContent = bandera(moneda);
        boton.querySelector('.item-nombre').textContent = n;
        boton.querySelector('.item-codigo').textContent = moneda.codigo;
        fila.append(boton);
        filas.push(fila);
      }
    }
    $('lista').replaceChildren(...filas);
  };

  buscador.value = '';
  buscador.oninput = filtrar;
  $('lista').onclick = (e) => {
    const boton = e.target.closest('button[data-codigo]');
    if (!boton) return;
    dialogo.close();
    agregarMoneda(buscar(boton.dataset.codigo));
  };
  filtrar();
  dialogo.showModal();
  $('lista').scrollTop = 0;
}

function agregarMoneda(moneda) {
  if (tarjetas.size >= MAXIMO || tarjetas.has(moneda.codigo)) return;
  if (moneda.origen === Origen.CRIPTO && !cotizaciones.criptos[moneda.codigo]) {
    const guardada = almacen.cargarCripto(moneda.codigo);
    if (guardada) cotizaciones = new Cotizaciones(cotizaciones.argentina, cotizaciones.mundo, { ...cotizaciones.criptos, [moneda.codigo]: guardada });
  }
  ponerTarjeta(moneda);
  guardarMonedas();
  mostrarMonedas();
  // Su monto se calcula ya con lo guardado, y se pide su cotización al día.
  mostrarCotizaciones();
  if (moneda.origen !== Origen.PESO) descargar();
}

function quitarMoneda(codigo) {
  if (tarjetas.size <= MINIMO) return;
  const tarjeta = tarjetas.get(codigo);
  if (!tarjeta) return;
  tarjetas.delete(codigo);
  tarjeta.vista.remove();
  if (origen === codigo) origen = tarjetas.keys().next().value;
  guardarMonedas();
  mostrarMonedas();
  mostrarCotizaciones();
}

function guardarMonedas() {
  almacen.monedas = [...tarjetas.values()].map((t) => t.moneda);
}

/** Hasta [MAXIMO] monedas y al menos [MINIMO]; el selector del dólar, solo si se usa. */
function mostrarMonedas() {
  $('agregar').hidden = tarjetas.size >= MAXIMO;
  const sePuedeQuitar = tarjetas.size > MINIMO;
  for (const t of tarjetas.values()) t.quitar.hidden = !sePuedeQuitar;
  const usaDolar = [...tarjetas.values()].some((t) => t.moneda.origen === Origen.DOLAR || t.moneda.origen === Origen.MUNDO);
  $('bloque-dolar').hidden = !usaDolar;
}

/** El nombre en pantalla: el dólar lleva el tipo elegido (Dólar blue). */
function nombreEnPantalla(moneda) {
  return moneda.origen === Origen.DOLAR ? 'Dólar ' + CASAS[casa] : nombre(moneda);
}

// ---- Montos y conversión ----

/** Con el foco, el monto queda sin separador de miles para editarlo; sin el foco, con separador. */
function alCambiarFoco(tarjeta, foco) {
  const { monto, moneda } = tarjeta;
  const valorEscrito = leer(monto.value);
  if (valorEscrito === null) return;
  monto.value = foco ? editable(valorEscrito, moneda.decimales) : mostrar(valorEscrito, moneda.decimales);
  // Safari ubica el cursor después del foco: se selecciona todo un instante más tarde.
  if (foco) setTimeout(() => { if (document.activeElement === monto) monto.setSelectionRange(0, monto.value.length); }, 0);
}

function escribir(tarjeta) {
  const { monto, moneda } = tarjeta;
  const escrito = monto.value;
  const limpio = normalizar(escrito, moneda.decimales);
  if (limpio !== escrito) {
    const cursor = (monto.selectionEnd ?? escrito.length) + limpio.length - escrito.length;
    monto.value = limpio;
    const posicion = Math.max(0, Math.min(limpio.length, cursor));
    monto.setSelectionRange(posicion, posicion);
  }
  origen = moneda.codigo;
  convertir();
}

/** Calcula las otras monedas a partir de la que se escribió, con el dólar y el valor elegidos. */
function convertir() {
  const de = tarjetas.get(origen);
  if (!de) return;
  const monto = leer(de.monto.value);
  for (const tarjeta of tarjetas.values()) {
    if (tarjeta === de) continue;
    const resultado = monto === null ? null : cotizaciones.convertir(monto, de.moneda, tarjeta.moneda, casa, valor);
    const { decimales } = tarjeta.moneda;
    tarjeta.monto.value = resultado === null ? ''
      : document.activeElement === tarjeta.monto ? editable(resultado, decimales) : mostrar(resultado, decimales);
  }
}

// ---- Tipo de dólar y valor ----

/**
 * Marca en el selector [grupo] la opción [guardada] (o la primera, si ya no existe) y devuelve la marcada.
 * Cada cambio llama a [alCambiar] y vuelve a mostrar las cotizaciones y la conversión.
 */
function elegir(grupo, opciones, guardada, alCambiar) {
  const marcada = opciones.includes(guardada) ? guardada : opciones[0];
  for (const radio of document.querySelectorAll(`input[name="${grupo}"]`)) {
    radio.checked = radio.value === marcada;
    radio.addEventListener('change', () => {
      if (!radio.checked) return;
      alCambiar(radio.value);
      mostrarCotizaciones();
    });
  }
  return marcada;
}

// ---- Cotizaciones ----

function descargar() {
  clearTimeout(refresco);
  if (descargando) {
    pendiente = true;
    return;
  }
  descargando = true;
  mostrarEstado();
  const monedas = [...tarjetas.values()].map((t) => t.moneda);
  actualizar(almacen, monedas, cotizaciones, Date.now()).then(terminarDescarga, () => {
    // Un error inesperado no deja la app trabada en "Actualizando…".
    descargando = false;
    mostrarEstado();
  });
}

function terminarDescarga(resultado) {
  descargando = false;
  // Se suman a lo que hay: mientras tanto pudo haberse agregado una cripto con su cotización guardada.
  const nuevas = resultado.cotizaciones;
  cotizaciones = new Cotizaciones(nuevas.argentina, nuevas.mundo, { ...cotizaciones.criptos, ...nuevas.criptos });
  problemas = resultado.problemas;
  if (!problemas.length) alDia = Date.now();
  mostrarCotizaciones();
  mostrarEstado();
  if (pendiente) {
    pendiente = false;
    descargar();
  } else if (!document.hidden) {
    refresco = setTimeout(descargar, INTERVALO_MS);
  }
}

/** El panel con la cotización de cada moneda en pantalla (menos el peso) y la conversión. */
function mostrarCotizaciones() {
  $('titulo-cotizacion').textContent = `Cotización (${valor})`;
  const filas = [];
  for (const { moneda, nombre: etiqueta } of tarjetas.values()) {
    etiqueta.textContent = nombreEnPantalla(moneda);
    if (moneda.origen === Origen.PESO) continue;
    const fila = document.createElement('div');
    fila.className = 'fila';
    fila.dataset.codigo = moneda.codigo;
    fila.innerHTML = '<div class="fila-principal"><span class="fila-nombre"></span><span class="fila-valor"></span></div><div class="fila-detalle"></div>';
    fila.querySelector('.fila-nombre').textContent = nombreEnPantalla(moneda);
    const enPesos = cotizaciones.pesosPor(moneda, casa, valor);
    fila.querySelector('.fila-valor').textContent = enPesos === null ? 'Sin dato' : pesos(enPesos);
    fila.querySelector('.fila-detalle').textContent = detalle(moneda);
    filas.push(fila);
  }
  $('filas-cotizacion').replaceChildren(...filas);
  convertir();
}

function detalle(moneda) {
  switch (moneda.origen) {
    case Origen.DOLAR: {
      const dolar = cotizaciones.dolar(casa);
      return dolar ? compraYVenta(dolar) : '';
    }
    case Origen.OFICIAL: {
      const oficial = cotizaciones.argentina?.oficiales[moneda.codigo];
      return oficial ? compraYVenta(oficial) : '';
    }
    case Origen.CRIPTO: {
      const cripto = cotizaciones.criptos[moneda.codigo];
      if (!cripto) return '';
      const exchanges = cripto.exchanges === 1 ? '1 exchange' : `mediana de ${cripto.exchanges} exchanges`;
      const { cotizacion } = cripto;
      return `Compra ${compra(cotizacion)} · Venta ${pesos(cotizacion.venta)} · ${exchanges} · ${diaYHora(cotizacion.fecha)}`;
    }
    case Origen.MUNDO: {
      const unidades = cotizaciones.porDolar(moneda);
      const { mundo } = cotizaciones;
      if (unidades === null || !mundo) return '';
      return `1 US$ = ${mostrar(unidades)} ${moneda.codigo} · con el dólar ${CASAS[casa]} · ${diaYHora(mundo.actualizado)}`;
    }
    default:
      return '';
  }
}

const compraYVenta = (cotizacion) => `Compra ${compra(cotizacion)} · Venta ${pesos(cotizacion.venta)} · ${diaYHora(cotizacion.fecha)}`;

const compra = (cotizacion) => (cotizacion.compraValida === null ? 'Sin dato' : pesos(cotizacion.compraValida));

function mostrarEstado() {
  const boton = $('actualizar');
  boton.disabled = descargando;
  boton.textContent = descargando ? 'Actualizando…' : 'Actualizar';
  // Si alguna fuente falló, se avisa con la fecha de la cotización guardada más vieja de las que fallaron.
  const fechas = problemas.map((p) => p.guardadaDel).filter((t) => t != null);
  const guardadaDel = fechas.length ? Math.min(...fechas) : null;
  const primera = problemas[0];
  const ultima = cotizaciones.ultimaObtenida();
  const sinConexion = problemas.some((p) => p.sinConexion);
  let texto;
  if (!primera && alDia > 0) texto = `Cotizaciones al día · ${hora(alDia)}`;
  // Al abrir, hasta que llegan las nuevas, se ve cuándo se obtuvieron las guardadas.
  else if (!primera && ultima !== null) texto = `Última cotización: ${diaYHora(ultima)}`;
  else if (!primera) texto = 'Buscando cotizaciones…';
  else if (sinConexion && guardadaDel !== null) texto = `Sin conexión. Se usa la última cotización, del ${diaYHora(guardadaDel)}.`;
  else if (sinConexion) texto = 'Sin conexión y todavía no hay cotizaciones guardadas. Conectate y tocá Actualizar.';
  else if (guardadaDel !== null) texto = `${primera.fuente} no responde. Se usa la última cotización, del ${diaYHora(guardadaDel)}.`;
  else texto = `${primera.fuente} no responde y todavía no hay cotizaciones guardadas. Probá de nuevo en un rato.`;
  $('estado').textContent = texto;
  $('fila-estado').classList.toggle('aviso', Boolean(primera));
}

// ---- Instalar en la pantalla de inicio ----

const agente = navigator.userAgent;
const esIPhone = /iPhone|iPod/.test(agente);
// Safari del iPad se presenta como una Mac: se lo reconoce porque tiene pantalla táctil.
const esIOS = esIPhone || /iPad/.test(agente) || (/Macintosh/.test(agente) && navigator.maxTouchPoints > 1);
/** El aviso para instalar de Chrome y Edge (Android y compu); Safari no lo tiene. */
let pedidoInstalar = null;

const instalada = () => navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;

function prepararInstalacion() {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    pedidoInstalar = e;
    mostrarInstalar();
  });
  window.addEventListener('appinstalled', () => {
    pedidoInstalar = null;
    mostrarInstalar();
  });
  $('instalar-boton').addEventListener('click', instalar);
  $('instalar-enlace').addEventListener('click', instalar);
  $('instalar-cerrar').addEventListener('click', () => {
    almacen.instalarOculto = true;
    mostrarInstalar();
  });
  mostrarInstalar();
}

/** La invitación, si se puede instalar y no se cerró; el enlace de abajo, siempre que se pueda. */
function mostrarInstalar() {
  const sePuede = !instalada() && (esIOS || pedidoInstalar !== null);
  $('instalar').hidden = !sePuede || almacen.instalarOculto;
  $('nota-instalar').hidden = !sePuede;
}

async function instalar() {
  if (pedidoInstalar) {
    // El aviso del navegador se puede mostrar una sola vez.
    const pedido = pedidoInstalar;
    pedidoInstalar = null;
    pedido.prompt();
    await pedido.userChoice.catch(() => null);
    mostrarInstalar();
    return;
  }
  $('titulo-instalar').textContent = esIPhone ? 'Instalar en el iPhone' : 'Instalar en el iPad';
  $('donde-compartir').textContent = esIPhone ? 'en la barra de abajo de Safari' : 'arriba a la derecha de Safari';
  $('dialogo-instalar').showModal();
}

function sinTildes(texto) {
  return texto.normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase();
}

iniciar();
