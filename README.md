# Oh My Mooscles!

App Android que recibe por Bluetooth las mediciones de la pesa Xiaomi Body Composition Scale S400 y muestra el progreso muscular a partir del peso, las medidas corporales y la fuerza. Los datos se guardan en el teléfono y la app no usa internet.

![Progreso, gimnasio, historial y recepción de una medición, con datos de ejemplo](docs/capturas.png)

## Funciones

- **Medición:** recibe el peso, el pulso y las dos lecturas de impedancia, y avisa cuando la medición está completa.
- **Progreso:** compara las últimas 2 semanas con el período de 3 a 6 semanas antes. El resultado depende de la meta: ganar músculo, bajar grasa o mantener.
- **Gimnasio:** registra ejercicios de parte superior, parte inferior y cuerpo completo, con peso, repeticiones y series. Admite discos por lado, máquinas con ayuda y ejercicios sin peso.
- **Historial:** gráficos por indicador y registros editables.
- **Varias personas:** cada persona usa la app en su teléfono con su propio perfil. La app pregunta de quién es una medición cuando el peso difiere en más de 2 kg del último.

## Requisitos

- Pesa Xiaomi S400 vinculada a una cuenta de Xiaomi.
- Teléfono con Android 12 o superior.
- JDK 21 y Android SDK 37.2.

## Configuración

La pesa cifra sus datos. Para leerlos se necesitan su dirección MAC y su clave Bluetooth (*BLE key*), que se obtienen con [Xiaomi Cloud Tokens Extractor](https://github.com/PiotrMachowski/Xiaomi-cloud-tokens-extractor).

```bash
cp config.example.json config.json
```

Reemplaza los valores de `config.json` por los de tu pesa. Git ignora ese archivo. El APK compilado contiene la clave, por lo que solo debe compartirse con quienes usan la misma pesa.

## Compilación

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`lector.swift` lee la pesa desde un Mac y sirve para comprobar la configuración:

```bash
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

## Créditos

- Formato de las tramas Bluetooth y datos de prueba: [xiaomi-ble](https://github.com/Bluetooth-Devices/xiaomi-ble).
- Íconos: [Lucide](https://lucide.dev), licencia ISC.
- Tipografías: Poppins y Montserrat, licencia SIL OFL 1.1.

Los textos de las licencias están en [`licencias/`](licencias/). El proyecto no está afiliado a Xiaomi.
