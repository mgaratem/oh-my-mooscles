# Oh My Mooscles!

App Android que recibe por Bluetooth las mediciones de [pesas Xiaomi compatibles](#pesas-compatibles) y muestra el progreso muscular a partir del peso, las medidas corporales y la fuerza. Los datos se guardan en el teléfono. La app usa internet solo para vincular la pesa u obtener su clave con la cuenta de Xiaomi.

![Progreso, gimnasio, historial y recepción de una medición, con datos de ejemplo](docs/capturas.png)

## Funciones

- **Medición:** recibe el peso, el pulso y las dos lecturas de impedancia, y avisa cuando la medición está completa.
- **Progreso:** compara las últimas 2 semanas con el período de 3 a 6 semanas antes. El resultado depende de la meta: ganar músculo, bajar grasa o mantener.
- **Gimnasio:** registra ejercicios de parte superior, parte inferior y cuerpo completo, con peso, repeticiones y series. Admite discos por lado, máquinas con ayuda y ejercicios sin peso.
- **Historial:** gráficos por indicador y registros editables.
- **Varias personas:** cada persona usa la app en su teléfono con su propio perfil. La app pregunta de quién es una medición cuando el peso difiere en más de 2 kg del último.

## Requisitos

- Pesa compatible.
- Cuenta de Xiaomi, que se usa solo al conectar la pesa. La pesa tiene que quedar vinculada a esa cuenta: lo hace esta app si la pesa es nueva, o Xiaomi Home si ya la usabas.
- Teléfono con Android 12 o superior.

### Pesas compatibles

| Pesa | Modelo | Estado |
|---|---|---|
| Xiaomi Body Composition Scale S400 | MJTZC01YM | Compatible |
| Mijia Body Composition Scale S400 Pro | MJTZC03YM | Sin probar |
| Xiaomi Smart Scale S200 | MJTZC02YM | Pendiente |
| Xiaomi Body Composition Scale 4 Pro | MJTZC05YM | Pendiente |

## Instalación

La app está en fase beta.

1. En el teléfono, abre la [lista de versiones](https://github.com/mgaratem/oh-my-mooscles/releases) y descarga `OhMyMooscles.apk` de la más reciente.
2. Abre el archivo y permite la instalación desde el navegador cuando Android lo pida.
3. Abre la app, crea tu perfil y conecta la pesa.

## Conexión de la pesa

La pesa cifra sus datos con una clave que se crea al vincularla a una cuenta de Xiaomi. Sin ese vínculo la app no puede leer las mediciones. Después de crear el perfil, elige una opción:

- **Mi pesa es nueva:** la app vincula la S400 a tu cuenta y guarda la clave. Inicia sesión en la página de Xiaomi y súbete un momento a la pesa para despertarla. Esta opción está sin probar con una pesa real.
- **Ya la usé con otra app:** la app busca la clave de una S400 o S400 Pro ya vinculada. Antes de elegirla, la pesa debe aparecer en Xiaomi Home con la misma cuenta. Inicia sesión en la página de Xiaomi y elige tu pesa.

Xiaomi da 5 minutos para iniciar sesión. Al terminar, la app vuelve a mostrarse; si la página sigue abierta, ciérrala. Si aparece "Código QR caducado", toca **Abrir una página nueva** en la app.

Una S400 que perteneció a otra persona se restablece manteniendo presionado durante 7 segundos el botón que está bajo la tapa de las pilas. El procedimiento borra los datos guardados en la pesa y su vínculo anterior, según el [soporte de Xiaomi](https://www.mi.com/global/support/faq/details/KA-235577/).

La contraseña se escribe solo en la página de Xiaomi. La app usa la sesión para conectar la pesa y no la guarda. La clave queda en el almacenamiento privado de la app. Al vincular una pesa nueva, Xiaomi recibe su dirección MAC y su clave, igual que con Xiaomi Home.

La opción **Ya tengo la clave** permite ingresar la dirección MAC y la clave Bluetooth a mano. Ambas se obtienen también con [Xiaomi Cloud Tokens Extractor](https://github.com/PiotrMachowski/Xiaomi-cloud-tokens-extractor).

La conexión usa una API de Xiaomi sin documentación pública, que puede cambiar.

## Compilación

Esta sección es para modificar el código. Para usar la app basta con la [instalación](#instalación) en el teléfono.

Requiere [Android Studio](https://developer.android.com/studio), que incluye el SDK de Android, y JDK 21. El proyecto usa Android SDK 37.2. Las carpetas del SDK de los ejemplos son las que Android Studio usa por defecto. El último comando instala la app en un teléfono conectado por USB con la depuración USB activada.

### macOS

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
cd android
./gradlew testDebugUnitTest assembleDebug
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

### Linux

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
cd android
./gradlew testDebugUnitTest assembleDebug
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

### Windows (PowerShell)

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

### Lector de escritorio (macOS)

`lector.swift` muestra las mediciones de una S400 (MJTZC01YM) en la terminal de un Mac. Toma la MAC y la clave de `config.json`, un archivo que Git ignora:

```bash
cp config.example.json config.json
swift lector.swift
```

## Cálculos

| Dato | Método |
|---|---|
| Masa libre de grasa | Wu et al. 2015, impedancia de pie a pie. Error estándar de 3,17 kg |
| Músculo esquelético | Janssen et al. 2000 |
| Agua, proteína y mineral óseo | Proporciones fijas de la masa libre de grasa (Brozek et al. 1963) |
| Metabolismo basal | Katch-McArdle |
| Exceso de grasa | Criterio de la comisión de The Lancet (Rubino et al. 2025) |
| Peso máximo para una repetición | Epley, hasta 15 repeticiones |

La fuerza de cada zona es la mediana del cambio de sus ejercicios. Los umbrales que definen un cambio de medidas o de fuerza son propios de la app y están en `Progreso.kt`.

La app es un proyecto personal y no reemplaza una evaluación de salud.

## Licencia

- **Código:** [MIT](LICENSE).
- **Conexión con la cuenta de Xiaomi:** basada en [Xiaomi Cloud Tokens Extractor](https://github.com/PiotrMachowski/Xiaomi-cloud-tokens-extractor), licencia MIT.
- **Vinculación de la pesa:** basada en [Xiaomi S400 Local](https://github.com/kbpk/xiaomi-s400-homeassistant), licencia MIT.
- **Meme:** el ícono y la pantalla de inicio usan el personaje de "My mooscles are getting bigger", con modificaciones. El personaje y la imagen original pertenecen a sus autores, y la licencia MIT de este proyecto no los cubre.

Los avisos de las demás bibliotecas y tipografías están en [`licencias/`](licencias/README.md). El proyecto no está afiliado a Xiaomi ni a los autores del meme.
