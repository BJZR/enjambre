# Cambios

## 1.0.0 — 11 de diciembre de 2026

Primera versión pública.

- Gestor de agentes ilimitados: crear, editar, duplicar, borrar, importar y exportar.
- Cada agente con proveedor, modelo, clave API, URL base, prompt, temperatura y máximo de tokens propios.
- Catálogo integrado de 489 modelos de 14 proveedores, con 59 modelos gratuitos de OpenCode y 16 de OpenRouter.
- Chat con streaming SSE, razonamiento visible, Markdown, contador de tokens y botón de parada.
- Anthropic con su API nativa (`/v1/messages`), además del protocolo compatible con OpenAI.
- Bucle de agente con hasta 8 rondas de herramientas.
- Herramientas: archivos, HTTP, búsqueda web, portapapeles, notificaciones, apps, enlaces, compartir y shell sin root.
- Servidores MCP por agente mediante Streamable HTTP.
- Workspace privado por agente y memoria persistente por conversación.
- Dos APK: compatible (Android 6+) y universal (Android 8+), firmados con la misma clave.
