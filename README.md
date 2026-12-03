# Antena Mundo

Radio de todo el mundo para Android: miles de emisoras, logos oficiales, reproducción en segundo plano, Android Auto, temporizador para dormir y despertador con radio.

Hecho por Calin en Guatemala.

---

## Qué trae

| Función | Detalle |
|---|---|
| Catálogo mundial | Radios de casi todos los países, gratis y sin clave, vía [Radio Browser](https://www.radio-browser.info) |
| Logos oficiales | Cada emisora trae su logo (de su propia web). Si no tiene, se muestran sus iniciales |
| Segundo plano | Sigue sonando con la pantalla apagada, con otras apps abiertas o si cierras la app desde recientes |
| Controles en todas partes | Notificación, pantalla bloqueada, audífonos, Bluetooth, reloj y Android Auto |
| Android Auto | Favoritas, recientes, populares, top mundial, tus listas y búsqueda por voz |
| Mundo | Globo con continentes reales: arrástralo, acércalo con dos dedos y, al detenerte sobre una ciudad, suena su radio. Las emisoras se ven como luces de ciudad |
| Inicio | Globo que gira con las emisoras reales del mundo y botón **Viaje sorpresa** |
| Podcasts | Top de tu país, búsqueda, seguir programas, episodios que recuerdan dónde te quedaste, velocidad 0.75x a 2x y saltos de 10/30 s. También en Android Auto |
| Explorar | Búsqueda por nombre o por voz, por país, género e idioma; filtros de calidad y "solo las que funcionan" |
| Reproductor | Canción que suena ahora (si la emisora la envía), botón para buscarla, compartir y abrir la web de la radio |
| Reconexión automática | Si se cae el internet, vuelve a conectar sola |
| Dormir | Temporizador de 15 a 90 min que baja el volumen poco a poco |
| Despertador | Te despierta con tu radio, sube el volumen poco a poco y, si la radio no conecta, suena un tono de respaldo |
| Ecualizador | Normal, Más bajos, Voz clara, Carro y Noche |
| Mis ondas | Favoritas, historial y listas propias ("Para el carro", "Para dormir"…) |
| Respaldo | Favoritas, listas y ajustes se guardan en el respaldo de Google del teléfono |

---

## 1. Subirla a GitHub

1. Crea un repositorio nuevo, por ejemplo **AntenaMundo**.
2. Descomprime el .zip y sube **todo el contenido** de la carpeta `AntenaMundo` (arrastra los archivos y carpetas a la página del repositorio).
3. Revisa que se haya subido la carpeta oculta **`.github`**. Si no aparece:
   *Add file → Create new file*, escribe el nombre `.github/workflows/build.yml` y pega el contenido de ese archivo.

## 2. Descargar el APK (sin instalar nada en tu compu)

1. En tu repositorio entra a la pestaña **Actions**.
2. Abre la última ejecución de **Compilar Antena Mundo** (tarda unos 5–8 minutos).
3. Abajo, en **Artifacts**, descarga **AntenaMundo-APK**.
4. Pasa el `.apk` a tu teléfono e instálalo (Android te pedirá permitir "instalar apps desconocidas").

> Si la compilación falla, abre el paso en rojo, copia el error y pásamelo.

## 3. Verla en Android Auto (carro)

Android Auto solo muestra apps de Play Store, **a menos que** actives esto una vez:

1. En el teléfono abre **Ajustes → Android Auto**.
2. Toca **Versión** unas 10 veces hasta que diga que activaste el modo desarrollador.
3. Menú de los tres puntos → **Configuración de desarrollador** → activa **Fuentes desconocidas**.
4. Conecta el carro: Antena Mundo aparece junto a las apps de música.

Cuando la publiques en Play Store ya no hace falta este paso.

## 4. Abrirla en Android Studio (opcional)

*File → Open* → elige la carpeta `AntenaMundo` → espera a que sincronice → botón ▶ con tu teléfono conectado.

## 5. Publicar en Play Store

1. Crea tu llave de firma (una sola vez, **guárdala muy bien: sin ella no puedes actualizar la app**):
   ```
   keytool -genkeypair -v -keystore antena.jks -alias antena -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Conviértela a texto: `base64 -w 0 antena.jks > antena.txt` (en Windows: `certutil -encode antena.jks antena.txt` y borra las líneas BEGIN/END).
3. En GitHub: *Settings → Secrets and variables → Actions → New repository secret*. Crea:
   - `ANTENA_KEYSTORE_BASE64` → el contenido de `antena.txt`
   - `ANTENA_KEYSTORE_PASSWORD` → la contraseña de la llave
   - `ANTENA_KEY_ALIAS` → `antena`
   - `ANTENA_KEY_PASSWORD` → la contraseña de la llave
4. La próxima compilación genera también **AntenaMundo-PlayStore** (`.aab`), que es lo que subes a Play Console.
5. Antes de cada nueva versión sube `versionCode` (y `versionName`) en `app/build.gradle.kts`.

Para Play Console te pedirán una política de privacidad. La app no crea cuentas ni envía datos personales; solo consulta el catálogo de radios y descarga los streams y logos de cada emisora.

---

## Cómo está hecha

- **Kotlin + Jetpack Compose** (pantallas)
- **Media3 / ExoPlayer** (`PlaybackService`): segundo plano, notificación, Android Auto, Bluetooth, reconexión, temporizador, ecualizador y despertador
- **Radio Browser API** (`RadioApi`): catálogo abierto; cambia de servidor espejo si uno falla
- **DataStore** (`Library`): favoritas, historial, listas, ajustes y despertador
- **Coil**: descarga y guarda en caché los logos de las emisoras

```
app/src/main/java/com/calin/antenamundo/
├── AntenaApp.kt              arranque de la app
├── data/                     catálogo de radios y lo que guardas
├── playback/                 servicio de reproducción + Android Auto
├── alarm/                    despertador
└── ui/                       pantallas (Inicio, Explorar, Reproductor, Dormir, Mis ondas, Ajustes)
```

## Créditos

- Catálogo de emisoras: [Radio Browser](https://www.radio-browser.info), proyecto comunitario y gratuito.
- Podcasts: directorio público de Apple Podcasts y el RSS de cada programa.
- Mapa del mundo: [Natural Earth](https://www.naturalearthdata.com) (dominio público).
- Logos y transmisiones: pertenecen a cada emisora.
- Tipografías Unbounded y Sora: SIL Open Font License (ver carpeta `licenses`).
