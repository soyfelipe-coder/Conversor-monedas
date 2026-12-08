# Conversor

App de Android que convierte entre **pesos argentinos, reales y dólares** al instante: se escribe un monto en cualquiera de los tres y los otros dos se calculan solos.

- **Cotizaciones en tiempo real** de [DolarApi.com](https://dolarapi.com) (gratuita y sin clave): se actualizan al abrir la app, cada 60 segundos mientras está a la vista y con el botón **Actualizar**.
- **Dólar a elección:** oficial, blue, MEP o tarjeta. La app recuerda el último elegido.
- **Real oficial** (la cotización del real en Argentina), independiente del dólar elegido. Entre dólares y reales se convierte pasando por los pesos.
- Se convierte con el **valor de venta**; la pantalla también muestra la compra y la fecha de cada cotización.
- **Sin conexión:** usa la última cotización obtenida y lo avisa con la fecha en que se obtuvo. Si DolarApi no responde, lo dice aparte.
- **Liviana:** un APK de unos 35 KB, sin librerías externas (solo el framework de Android) y sin procesos en segundo plano.
- **No queda nada en memoria al cerrarla:** el botón Atrás cierra la app del todo (termina su proceso y la saca de las recientes). En el teléfono solo se guardan la última cotización y el tipo de dólar elegido; los montos que se escriben no se guardan, y nada se copia a la nube ni a otro teléfono.
- Modo claro y oscuro según el sistema. Android 8.0 o superior.

## Instalar

1. Descargar `conversor-1.0.apk` de la sección **Releases** del repositorio.
2. Abrirlo en el teléfono y permitir la instalación de apps de origen desconocido para el navegador o el gestor de archivos, si Android lo pide.

## Compilar

Requiere JDK 17 o superior y el SDK de Android (plataforma 36).

```
./gradlew testDebugUnitTest   # pruebas: lógica y pantalla (Robolectric, con una DolarApi falsa local)
./gradlew assembleDebug       # APK de prueba
./gradlew assembleRelease     # APK optimizado (R8)
```

El release se firma con la clave que indica `keystore.properties` en la raíz (no se versiona):

```
storeFile=/ruta/a/conversor.jks
storePassword=...
keyAlias=conversor
keyPassword=...
```

Sin ese archivo, el release se firma con la clave de debug. Para que una versión nueva se instale encima de la anterior hay que firmarla con la misma clave; si no, se desinstala la anterior primero (no se pierde nada importante: solo la última cotización guardada).

## Código

| Archivo | Qué hace |
|---|---|
| `MainActivity.kt` | La pantalla: campos, selector del dólar, estado de la conexión, actualización periódica y cierre. |
| `Fuente.kt` | Descarga y lee las cotizaciones de DolarApi (`/v1/dolares` y `/v1/cotizaciones/brl`). |
| `Almacen.kt` | Guarda la última cotización y el dólar elegido. |
| `Conversor.kt` | La conversión entre las tres monedas. |
| `Formato.kt` | Números y fechas en formato argentino (1.660,50 y 08/12 14:32). |
