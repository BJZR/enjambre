# 🐝 Enjambre

**Tu enjambre de agentes de IA, dentro de tu Android.**

Enjambre es un gestor de agentes autónomos para Android. Crea **agentes ilimitados** y dale a cada uno su propio modelo, su clave API, su prompt, sus herramientas y su memoria. Todo corre en el teléfono: sin PC, sin servidor propio, sin cuentas y sin anuncios.

<p align="center">
  <a href="https://bjzr.github.io/enjambre/"><b>🌐 Página oficial y descargas</b></a>
</p>

---

## ¿Qué hace diferente a Enjambre?

No es otro cliente de chat. Es un **gestor de agentes**: cada agente es una entidad independiente con su configuración y su espacio de trabajo. Puedes tener un programador, un investigador, un operador del móvil y un asistente personal conviviendo en el mismo dispositivo, cada uno con su modelo y su clave.

- 🤖 **Agentes ilimitados** — crea, duplica, exporta, importa y borra sin límites.
- 🔑 **Una clave por agente** — usa OpenCode, OpenRouter, Google, Groq, OpenAI, Anthropic, xAI, Mistral, DeepSeek y más. O tu propio servidor compatible con OpenAI.
- 🧠 **489 modelos de 14 proveedores** incluidos, con contexto, precios, visión y soporte de herramientas. 59 modelos gratuitos de OpenCode y 16 de OpenRouter.
- 💬 **Chat integrado** con streaming, razonamiento visible, contador de tokens y renderizado Markdown.
- 🛠️ **Herramientas reales**: archivos, HTTP, búsqueda web, portapapeles, notificaciones, apps instaladas, abrir enlaces, compartir y shell sin root.
- 🔌 **MCP remoto** por agente (Streamable HTTP), con cabeceras personalizadas.
- 📁 **Workspace privado** por agente, aislado del resto de la app.
- 💾 **Memoria persistente** de cada conversación, guardada en el almacenamiento privado.
- 📦 **Importar / exportar / duplicar** agentes en JSON.
- 🪶 **Menos de 1 MB**, sin librerías nativas, sin trackers, sin publicidad.

## Descargas

| Versión | Android | Tamaño | Enlace |
| --- | --- | --- | --- |
| **Compatible** (recomendada) | 6.0+ (API 23) | 797 KB | [`enjambre-1.0.0-compatible.apk`](https://bjzr.github.io/enjambre/download/enjambre-1.0.0-compatible.apk) |
| **Universal** | 8.0+ (API 26) | 793 KB | [`enjambre-1.0.0-universal.apk`](https://bjzr.github.io/enjambre/download/enjambre-1.0.0-universal.apk) |

Las dos versiones son la misma app. La compatible llega a móviles más antiguos; la universal usa iconos adaptativos en Android 8+.

**Instalación:** descarga el APK → permite «Instalar apps desconocidas» para tu navegador o gestor de archivos → instala → abre Enjambre → crea un agente → pega tu clave API.

> Firma de los APK (SHA-256): `6b:ce:a0:92:a8:32:6f:5a:52:f2:73:47:ae:56:eb:1f:ba:c9:c6:c1:59:81:1b:8c:5b:2b:96:a4:f8:f1:6d:94`

## Primeros pasos

1. Abre **Enjambre** y toca **＋**.
2. Elige una plantilla (Asistente, Programador, Investigador, Operador Android o En blanco).
3. En el editor, elige **proveedor** y **modelo**.
4. Pega la **clave API** del proveedor. La app incluye enlaces a la página de claves de cada uno.
5. Vuelve y toca el agente para chatear.

### Claves gratuitas

- **OpenCode** — [opencode.ai](https://opencode.ai). Modelos gratis como `grok-code`, sin coste por token.
- **OpenRouter** — [openrouter.ai/keys](https://openrouter.ai/keys). Modelos con sufijo `:free`.
- **Google AI Studio**, **Groq**, **Cerebras** y otros tienen planes gratuitos.

### Proveedor propio (Ollama, LM Studio, servidor)

Elige **Proveedor personalizado**, escribe la URL base (por ejemplo `http://192.168.1.10:11434/v1`) y el ID del modelo. Enjambre añade `/chat/completions` automáticamente. Para HTTP en red local, la app permite tráfico en claro.

## Herramientas disponibles

| Herramienta | Qué hace |
| --- | --- |
| `fs_list` / `fs_read` / `fs_write` / `fs_delete` | Archivos del workspace del agente, con rutas confinadas a su carpeta. |
| `http_fetch` | Peticiones HTTP(S) con método, cabeceras y cuerpo. |
| `web_search` | Búsqueda web y resúmenes. |
| `time_now` / `device_info` | Fecha, modelo, Android, pantalla y batería. |
| `list_apps` | Apps instaladas (paquete y nombre). |
| `open_url` / `share_text` | Abre enlaces y el menú de compartir de Android. |
| `clipboard_get` / `clipboard_set` | Portapapeles. |
| `notify` | Notificaciones del sistema. |
| `shell` | `/system/bin/sh` sin root, dentro del workspace y con timeout. |

Cada agente activa solo las herramientas que tú elijas. Las rutas de archivos no pueden salir de su workspace.

## MCP

En el editor del agente puedes añadir servidores **MCP por Streamable HTTP**:

- Nombre y URL del servidor.
- Cabeceras opcionales en JSON (por ejemplo `Authorization`).
- Enjambre negocia `initialize`, lista herramientas y las expone al modelo como funciones.

## Privacidad

- Las claves, agentes, conversaciones y archivos viven **solo** en el almacenamiento privado de la app.
- La app no tiene servidor propio ni telemetría. Las peticiones van directamente del teléfono al proveedor que elijas.
- Al desinstalar la app se borran sus datos (Android puede conservar copias de seguridad si las tienes activadas).
- Exportar un agente incluye su clave API: compártelo con cuidado.

## Compilar

Requisitos: JDK 17, SDK de Android (platform 35), `aapt2`, `d8`, `apksigner`, `zipalign` y Kotlin 2.x. No hace falta Gradle.

```bash
export JAVA_HOME=/ruta/al/jdk-17
export SDK=/ruta/al/android-sdk
./build.sh              # compatible + universal
./build.sh compatible   # solo Android 6+
./build.sh universal    # solo Android 8+
```

El script compila recursos con `aapt2`, Kotlin con `kotlinc`, genera el DEX con `d8`, alinea, firma y deja los APK en `dist/` y `docs/download/`. La primera vez crea `enjambre.keystore` (contraseña `enjambre`); **conserva ese keystore** para que las actualizaciones se instalen encima.

### Catálogo de modelos

`app/src/main/assets/catalog.json` se genera desde [models.dev](https://models.dev):

```bash
node tools/gen_catalog.js models.json
```

## Estructura

```
app/src/main/java/com/bjzr/enjambre/
  App.kt              arranque, canal de notificaciones, log de fallos
  MainActivity.kt     lista de agentes, crear/duplicar/importar/exportar
  AgentEditActivity.kt modelo, clave, prompt, herramientas, MCP, workspace
  ChatActivity.kt     chat, streaming, burbujas, herramientas, menú
  AgentRunner.kt      bucle de agente (hasta 8 rondas de herramientas)
  Llm.kt              cliente OpenAI-compatible con SSE y reintentos
  Tools.kt            herramientas del dispositivo y del workspace
  Mcp.kt              cliente MCP Streamable HTTP
  Store.kt            persistencia de agentes y chats
  Catalog.kt          catálogo de proveedores y modelos
  Templates.kt        plantillas y paleta
  Ui.kt / Markdown.kt interfaz y renderizado
  Model.kt            modelos de datos
app/src/main/assets/catalog.json
tools/gen_catalog.js
docs/                 página oficial y APK
```

## Limitaciones conocidas

- No incluye OpenCode ni su binario: es una app independiente inspirada en su filosofía de agentes.
- El tool `shell` corre con los permisos de la app (sin root), no con los de un terminal completo.
- `list_apps` requiere la declaración `QUERY_ALL_PACKAGES` (incluida) en Android 11+.
- Algunos modelos gratuitos tienen límites de velocidad o de contexto impuestos por el proveedor.

## Licencia

MIT © 2026 BJZR. Consulta [LICENSE](LICENSE).
