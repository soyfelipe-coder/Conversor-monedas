# Conversor

App de Android que convierte entre **hasta 5 monedas** al instante: se escribe un monto en cualquiera y las otras se calculan solas. Al principio muestra pesos argentinos, reales y dólares, y se pueden agregar y quitar monedas (de 2 a 5).

- **Monedas para agregar** (botón **Agregar moneda**, con buscador por nombre o código):
  - **Argentina** ([DolarApi.com](https://dolarapi.com)): peso, dólar, euro, real, peso chileno y peso uruguayo, con las cotizaciones oficiales en pesos.
  - **Cripto** ([CriptoYa](https://criptoya.com)): bitcoin, ether, USDT, USDC, DAI, solana, BNB, litecoin, XRP, cardano y dogecoin. Se usa la mediana de los exchanges argentinos con precio del último día, para que uno raro no la mueva.
  - **Resto del mundo** ([ExchangeRate-API](https://www.exchangerate-api.com), `open.er-api.com`): 147 monedas, que se calculan pasando por el dólar elegido. Esta fuente actualiza una vez por día y da un solo valor (sin compra ni venta).
- **Quitar** una moneda con la × de su tarjeta. La app recuerda las monedas y su orden.
- **Cotizaciones en tiempo real:** se actualizan al abrir la app, cada 60 segundos mientras está a la vista y con el botón **Actualizar**. Solo se pide a cada fuente lo que hace falta para las monedas en pantalla.
- **Dólar a elección:** oficial, blue, MEP o tarjeta. Se usa para el dólar y para las monedas del resto del mundo, y el selector se ve solo si hay alguna de ellas en pantalla. La app recuerda el último elegido.
- **Valor a elección:** se convierte con el **promedio entre compra y venta** (por defecto), con la compra o con la venta. La app recuerda el último elegido. La pantalla muestra la compra, la venta y la fecha de cada cotización.
- **Sin conexión:** usa la última cotización obtenida y lo avisa con la fecha en que se obtuvo. Si una fuente no responde, lo dice con su nombre.
- **Liviana:** un APK de menos de 60 KB, sin librerías externas (solo el framework de Android) y sin procesos en segundo plano.
- **No queda nada en memoria al cerrarla:** el botón Atrás cierra la app del todo (termina su proceso y la saca de las recientes). En el teléfono solo se guardan las últimas cotizaciones, las monedas en pantalla, el tipo de dólar y el valor elegidos; los montos que se escriben no se guardan, y nada se copia a la nube ni a otro teléfono.
- Modo claro y oscuro según el sistema. Android 8.0 o superior.
- El uso gratis de ExchangeRate-API pide un enlace a su sitio ("Rates By Exchange Rate API") donde se muestran sus datos: está en la nota de abajo de la pantalla.

También hay una **versión web para iPad y iPhone** (carpeta `docs/`), con lo mismo: se instala desde Safari y abre sin conexión.

## Instalar en Android

1. Descargar el APK (`conversor-<versión>.apk`) de la sección **Releases** del repositorio, o abrirlo desde Google Drive.
2. Abrirlo en el teléfono y permitir la instalación de apps de origen desconocido para esa app (Drive, Archivos o el navegador), si Android lo pide.
3. En los Samsung, si no aparece el instalador, desactivar antes el **Bloqueador automático** (*Ajustes → Seguridad y privacidad → Bloqueador automático*). Se puede volver a activar después de instalar.

## Instalar en el iPad (iPadOS 15.4 o superior)

1. Abrir **Safari** en https://soyfelipe-coder.github.io/Conversor-monedas/
2. Tocar **Instalar** en la invitación de arriba (o *Instalar en la pantalla de inicio*, abajo de todo), que explica los pasos: **Compartir** (el cuadrado con la flecha hacia arriba) → **Agregar a pantalla de inicio** → **Agregar**. Safari no deja que una página se instale sola. En Chrome y Edge (Android o compu), el botón abre el aviso para instalar del navegador.
3. Abrirla una vez desde el ícono **con internet**: ahí se guarda la app y las primeras cotizaciones. Después abre también sin conexión, con la última cotización guardada.

La app instalada guarda sus datos aparte de Safari: borrar el historial de Safari no la afecta. Los montos que se escriben no se guardan.

La versión web se publica con **GitHub Pages** desde la carpeta `docs/` de `main` (*Settings → Pages → Deploy from a branch → main, /docs*). Cada cambio en `docs/` tiene que cambiar `VERSION` en `docs/sw.js`, para que el iPad descargue la versión nueva (la toma la próxima vez que se abre la app).

## Compilar

Requiere JDK 17 o superior y el SDK de Android (plataforma 36).

```
./gradlew testDebugUnitTest   # pruebas: lógica y pantalla (Robolectric, con las tres fuentes falsas en un servidor local)
./gradlew assembleDebug       # APK de prueba
./gradlew assembleRelease     # APK optimizado (R8)
node pruebas-web/pruebas.js   # pruebas de la versión web (Chromium con Playwright, con las fuentes simuladas)
```

El release se firma con la clave que indica `keystore.properties` en la raíz (no se versiona):

```
storeFile=/ruta/a/conversor.jks
storePassword=...
keyAlias=conversor
keyPassword=...
```

Sin ese archivo, el release se firma con la clave de debug. Para que una versión nueva se instale encima de la anterior hay que firmarla con la misma clave; si no, se desinstala la anterior primero (no se pierde nada importante: solo las últimas cotizaciones y las monedas elegidas).

## Código

| Archivo | Qué hace |
|---|---|
| `MainActivity.kt` | La pantalla: tarjetas de las monedas, agregar y quitar, selectores, estado de la conexión, actualización periódica y cierre. |
| `Catalogo.kt` | Las monedas que se pueden elegir, de dónde sale su cotización y cuántos decimales usan. |
| `Fuente.kt` | Descarga y lee las tres fuentes: DolarApi (`/v1/dolares` y `/v1/cotizaciones`), ExchangeRate-API (`/v6/latest/USD`) y CriptoYa (`/api/{cripto}/ars/1`). |
| `Actualizacion.kt` | Pide solo lo que necesitan las monedas en pantalla y guarda lo nuevo. ExchangeRate-API no se vuelve a pedir hasta su próxima actualización. |
| `Cotizaciones.kt` | Las cotizaciones conocidas y la conversión entre dos monedas, pasando por los pesos. |
| `Almacen.kt` | Guarda las últimas cotizaciones, las monedas en pantalla, el dólar y el valor elegidos. |
| `ListaMonedas.kt` | La lista para agregar una moneda, por grupos y con buscador. |
| `Nombres.kt` | El nombre en castellano y la bandera de cada moneda. |
| `Formato.kt` | Números y fechas en formato argentino (1.660,50 y 08/12 14:32). |

Versión web (`docs/`), sin librerías ni compilación:

| Archivo | Qué hace |
|---|---|
| `index.html`, `estilos.css` | La pantalla, con los mismos colores que la app de Android. |
| `app.js` | Lo mismo que `MainActivity.kt`: tarjetas, agregar y quitar, selectores, estado y actualización. |
| `logica.js` | Lo mismo que el resto de los `.kt`: catálogo, formato, fuentes, cotizaciones y lo guardado (en el `localStorage`). |
| `sw.js` | Guarda la app en el dispositivo para que abra sin conexión. |
| `manifest.webmanifest`, `icono*` | Nombre e ícono de la app instalada. |
