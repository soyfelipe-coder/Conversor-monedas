// Guarda la app en el dispositivo para que abra sin conexión. Las cotizaciones no pasan por acá:
// las pide app.js y, si no hay conexión, usa las últimas guardadas.

// Cambiar la versión en cada cambio de la app: así el iPad descarga la nueva y borra la vieja.
const VERSION = 'conversor-web-1';
const ARCHIVOS = [
  './',
  'index.html',
  'estilos.css',
  'app.js',
  'logica.js',
  'manifest.webmanifest',
  'icono.svg',
  'icono-180.png',
  'icono-192.png',
  'icono-512.png',
];

self.addEventListener('install', (evento) => {
  evento.waitUntil(
    caches.open(VERSION)
      .then((cache) => cache.addAll(ARCHIVOS.map((archivo) => new Request(archivo, { cache: 'reload' }))))
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener('activate', (evento) => {
  evento.waitUntil(
    caches.keys()
      .then((nombres) => Promise.all(nombres.filter((n) => n !== VERSION).map((n) => caches.delete(n))))
      .then(() => self.clients.claim()),
  );
});

// Los archivos de la app salen de lo guardado (abre al instante, con o sin conexión); el resto, de la red.
self.addEventListener('fetch', (evento) => {
  const pedido = evento.request;
  if (pedido.method !== 'GET' || new URL(pedido.url).origin !== self.location.origin) return;
  evento.respondWith(
    caches.match(pedido, { ignoreSearch: true }).then((guardada) => guardada ?? fetch(pedido)),
  );
});
