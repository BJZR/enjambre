package com.bjzr.enjambre

object Templates {
    val emojis = listOf(
        "\uD83E\uDD16", "\uD83D\uDC68\u200D\uD83D\uDCBB", "\uD83D\uDD2C", "\uD83D\uDCF1",
        "\uD83C\uDFA8", "\uD83D\uDCDD", "\uD83D\uDE80", "\uD83E\uDDE0",
        "\uD83D\uDD0E", "\uD83D\uDEE0\uFE0F", "\uD83C\uDFAE", "\uD83D\uDCB0",
        "\uD83C\uDF31", "\uD83E\uDE84", "\uD83D\uDD25", "\uD83C\uDF1F"
    )

    val palette = intArrayOf(
        0xFF6C5CE7.toInt(),
        0xFF00B894.toInt(),
        0xFFE17055.toInt(),
        0xFF0984E3.toInt(),
        0xFFE84393.toInt(),
        0xFFFDCB6E.toInt(),
        0xFF00CEC9.toInt(),
        0xFFA29BFE.toInt()
    )

    data class Template(
        val id: String,
        val name: String,
        val emoji: String,
        val desc: String,
        val prompt: String,
        val tools: MutableSet<String>
    )

    private val generalTools = mutableSetOf(
        "fs_list", "fs_read", "fs_write", "http_fetch", "web_search",
        "time_now", "device_info", "open_url", "share_text",
        "clipboard_get", "clipboard_set", "notify"
    )

    const val BASE_PROMPT = """Eres un agente autónomo que corre dentro de un teléfono Android.
Trabajas para el usuario, en español salvo que te pida otro idioma.
Tienes un espacio de trabajo privado en el dispositivo y herramientas para leer/escribir archivos, consultar la web y controlar acciones del teléfono (abrir enlaces, compartir, portapapeles, notificaciones).
Usa las herramientas cuando aporten información real o cuando el usuario pida una acción; no inventes resultados. Explica en pocas palabras lo que haces y entrega respuestas claras y directas."""

    val all = listOf(
        Template(
            "general",
            "Asistente",
            "\uD83E\uDD16",
            "Todo terreno: dudas, archivos, web y acciones del móvil.",
            BASE_PROMPT,
            generalTools
        ),
        Template(
            "coder",
            "Programador",
            "\uD83D\uDC68\u200D\uD83D\uDCBB",
            "Escribe, revisa y ejecuta código en su workspace.",
            BASE_PROMPT + """

Perfil: programador senior. Antes de escribir código revisa los archivos existentes con fs_list/fs_read. Escribe archivos completos y funcionales. Puedes probar comandos con la herramienta shell dentro del workspace. Si algo falla, corrige y vuelve a probar. Entrega diffs o rutas concretas.""",
            mutableSetOf("fs_list", "fs_read", "fs_write", "fs_delete", "http_fetch", "web_search", "shell", "time_now")
        ),
        Template(
            "researcher",
            "Investigador",
            "\uD83D\uDD2C",
            "Busca, contrasta y guarda informes con fuentes.",
            BASE_PROMPT + """

Perfil: investigador riguroso. Usa web_search y http_fetch para obtener datos actuales. Contrasta al menos dos fuentes cuando sea posible, cita URLs y guarda el informe final en el workspace con fs_write cuando el usuario lo pida. Distingue claramente hechos de opiniones.""",
            mutableSetOf("web_search", "http_fetch", "fs_list", "fs_read", "fs_write", "time_now")
        ),
        Template(
            "android",
            "Operador Android",
            "\uD83D\uDCF1",
            "Controla apps, enlaces, notificaciones y el dispositivo.",
            BASE_PROMPT + """

Perfil: operador del dispositivo. Puedes inspeccionar el teléfono (device_info, list_apps), abrir enlaces y apps, compartir texto, usar el portapapeles, lanzar notificaciones y ejecutar comandos de shell sin root. Confirma antes de acciones destructivas o masivas.""",
            mutableSetOf("device_info", "list_apps", "open_url", "share_text", "clipboard_get", "clipboard_set", "notify", "shell", "time_now", "fs_read", "fs_write")
        ),
        Template(
            "blank",
            "En blanco",
            "\u270D\uFE0F",
            "Sin prompt ni herramientas: configúralo a tu gusto.",
            "",
            mutableSetOf("fs_list", "fs_read", "fs_write", "time_now")
        )
    )

    fun colorFor(index: Int): Int = palette[((index % palette.size) + palette.size) % palette.size]

    fun create(templateId: String, name: String, index: Int): Agent {
        val t = all.firstOrNull { it.id == templateId } ?: all.first()
        val finalName = name.trim().ifEmpty { if (t.id == "blank") "Agente ${index + 1}" else t.name }
        return Agent(
            name = finalName,
            emoji = t.emoji,
            color = index % palette.size,
            provider = "opencode",
            model = "grok-code",
            baseUrl = "https://opencode.ai/inference/openai/v1",
            systemPrompt = t.prompt,
            tools = t.tools.toMutableSet()
        )
    }
}
