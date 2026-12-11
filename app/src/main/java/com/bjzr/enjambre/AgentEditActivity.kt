package com.bjzr.enjambre

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class AgentEditActivity : Activity() {
    private lateinit var agent: Agent
    private lateinit var form: LinearLayout
    private lateinit var nameField: EditText
    private lateinit var emojiField: EditText
    private lateinit var providerRow: TextView
    private lateinit var modelRow: TextView
    private lateinit var keyField: EditText
    private lateinit var baseField: EditText
    private lateinit var promptField: EditText
    private lateinit var tempField: EditText
    private lateinit var tokensField: EditText
    private lateinit var toolsHost: LinearLayout
    private lateinit var mcpHost: LinearLayout
    private var color = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("agentId") ?: run { finish(); return }
        agent = Store.getAgent(id) ?: run { finish(); return }
        color = agent.color
        setupWindow(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), statusBarHeight() + dp(8f), dp(14f), dp(8f))
        }
        top.addView(text(this, "\u2039", 30f, C.text).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f))
            setOnClickListener { saveAndExit() }
        })
        top.addView(text(this, "Editar agente", 18f, C.text, true).apply {
            setPadding(dp(6f), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(text(this, "Guardar", 14f, Color.WHITE, true).apply {
            background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, C.accent, 12f))
            setPadding(dp(16f), dp(9f), dp(16f), dp(9f))
            setOnClickListener { saveAndExit() }
        })
        root.addView(top)

        val scroll = ScrollView(this)
        form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(6f), dp(16f), dp(40f))
        }
        scroll.addView(form)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        buildForm()
    }

    private fun buildForm() {
        form.removeAllViews()
        section("Identidad")

        nameField = input(this, "Nombre", agent.name)
        form.addView(fieldLabel("Nombre"))
        form.addView(nameField)

        form.addView(fieldLabel("Emoji"))
        val emojiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        emojiField = input(this, "\uD83E\uDD16", agent.emoji).apply {
            layoutParams = LinearLayout.LayoutParams(dp(64f), ViewGroup.LayoutParams.WRAP_CONTENT)
            gravity = Gravity.CENTER
            filters = arrayOf(android.text.InputFilter.LengthFilter(4))
        }
        emojiRow.addView(emojiField)
        form.addView(emojiRow)
        form.addView(spacer(this, 8f))
        val emojiScroll = android.widget.HorizontalScrollView(this)
        val emojiChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Templates.emojis.forEach { e ->
            emojiChips.addView(text(this, e, 20f).apply {
                gravity = Gravity.CENTER
                background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, C.raised, 12f, 1f, C.line))
                layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { rightMargin = dp(6f) }
                setOnClickListener {
                    agent.emoji = e
                    emojiField.setText(e)
                }
            })
        }
        emojiScroll.addView(emojiChips)
        form.addView(emojiScroll)

        form.addView(fieldLabel("Color"))
        val colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val dots = mutableListOf<Pair<Int, TextView>>()
        Templates.palette.forEachIndexed { i, c ->
            val dot = text(this, "", 1f).apply {
                background = rounded(this@AgentEditActivity, c, 999f, if (i == color) 2.5f else 0f, Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { rightMargin = dp(8f) }
                isClickable = true
            }
            dot.setOnClickListener {
                color = i
                agent.color = i
                dots.forEach { (idx, v) ->
                    v.background = rounded(this@AgentEditActivity, Templates.palette[idx], 999f, if (idx == color) 2.5f else 0f, Color.WHITE)
                }
            }
            dots.add(i to dot)
            colorRow.addView(dot)
        }
        form.addView(colorRow)

        section("Modelo")
        form.addView(fieldLabel("Proveedor"))
        providerRow = rowValue("")
        providerRow.setOnClickListener { chooseProvider() }
        form.addView(providerRow)

        form.addView(fieldLabel("Modelo"))
        modelRow = rowValue("")
        modelRow.setOnClickListener { chooseModel() }
        form.addView(modelRow)
        if (Catalog.provider(this, agent.provider) == null) {
            form.addView(hint("Proveedor personalizado: toca el modelo para escribir su ID exacto (por ejemplo, llama3.1:8b)."))
        }

        form.addView(fieldLabel("Clave API de este agente"))
        val keyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        keyField = input(this, "sk-…  (se guarda en el dispositivo)", agent.apiKey, password = true)
        keyField.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        keyRow.addView(keyField)
        keyRow.addView(text(this, "\uD83D\uDC41", 18f, C.muted).apply {
            gravity = Gravity.CENTER
            background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, C.raised, 10f, 1f, C.line))
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { leftMargin = dp(6f) }
            setOnClickListener {
                val showing = keyField.inputType and InputType.TYPE_TEXT_VARIATION_PASSWORD == 0
                keyField.inputType = if (showing)
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                else InputType.TYPE_CLASS_TEXT
                keyField.setSelection(keyField.text.length)
            }
        })
        form.addView(keyRow)
        val prov = Catalog.provider(this, agent.provider)
        if (prov != null && prov.doc.isNotBlank()) {
            form.addView(text(this, "Obtener clave: ${prov.doc}", 11.5f, C.accent).apply {
                setPadding(dp(2f), dp(6f), 0, 0)
                setOnClickListener {
                    try {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(prov.doc)))
                    } catch (_: Exception) {
                    }
                }
            })
        }

        form.addView(fieldLabel("URL base (compatible con OpenAI)"))
        baseField = input(this, "https://…/v1", agent.baseUrl)
        form.addView(baseField)
        form.addView(hint("Se añade /chat/completions automáticamente. Sirve para Ollama, LM Studio o tu propio servidor."))
        refreshModelRows()

        section("Comportamiento")
        form.addView(fieldLabel("Prompt del sistema"))
        promptField = input(this, "Instrucciones permanentes del agente…", agent.systemPrompt, multiline = true)
        form.addView(promptField)

        val nums = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10f), 0, 0)
        }
        val tempCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tempCol.addView(fieldLabel("Temperatura"))
        tempField = input(this, "0.7", agent.temperature.toString()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        tempCol.addView(tempField)
        val tokCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tokCol.addView(fieldLabel("Máx. tokens"))
        tokensField = input(this, "4096", agent.maxTokens.toString()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        tokCol.addView(tokensField)
        nums.addView(tempCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nums.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10f), 1) })
        nums.addView(tokCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        form.addView(nums)

        section("Herramientas")
        form.addView(hint("El agente solo puede usar lo que actives aquí. Las herramientas de archivos están limitadas a su workspace privado."))
        val switches = mutableListOf<Pair<String, Switch>>()
        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6f), 0, dp(4f))
        }
        quick.addView(accentButton(this, "Todas") {
            agent.tools = Tools.all.map { it.name }.toMutableSet()
            switches.forEach { (name, sw) -> sw.isChecked = true }
        })
        quick.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
        quick.addView(ghostButton(this, "Ninguna") {
            agent.tools = mutableSetOf()
            switches.forEach { (_, sw) -> sw.isChecked = false }
        })
        form.addView(quick)
        toolsHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Tools.all.forEach { spec ->
            val sw = Switch(this).apply {
                isChecked = agent.tools.contains(spec.name)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) agent.tools.add(spec.name) else agent.tools.remove(spec.name)
                }
            }
            switches.add(spec.name to sw)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(this@AgentEditActivity, C.surface, 12f, 1f, C.line)
                setPadding(dp(12f), dp(9f), dp(10f), dp(9f))
                setOnClickListener { sw.isChecked = !sw.isChecked }
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, dp(8f), 0)
            }
            col.addView(text(this, spec.name, 13.5f, C.text, true, mono = true))
            col.addView(text(this, spec.description, 11f, C.dim))
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(sw)
            toolsHost.addView(row)
            toolsHost.addView(spacer(this, 7f))
        }
        form.addView(toolsHost)

        section("MCP (HTTP)")
        form.addView(hint("Conecta servidores MCP remotos (Streamable HTTP). Cada agente usa los suyos. Ejemplo: https://servidor/mcp"))
        mcpHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        renderMcp()
        form.addView(mcpHost)
        form.addView(spacer(this, 8f))
        form.addView(accentButton(this, "\uFF0B  Añadir servidor MCP") { editMcp(-1) })

        section("Workspace")
        form.addView(text(this, Store.workspace(agent.id).absolutePath, 11.5f, C.muted, mono = true))
        form.addView(spacer(this, 8f))
        form.addView(accentButton(this, "Ver archivos del workspace") { showWorkspace("") })

        section("Zona peligrosa")
        form.addView(pill(this, "Borrar este agente", C.red, C.redSoft, 14f) {
            confirm(this, "Borrar ${agent.name}", "Se borrarán su configuración, memoria y archivos del workspace.", "Borrar", true) {
                Store.deleteAgent(agent.id)
                finish()
            }
        })
        form.addView(spacer(this, 30f))
    }

    private fun section(title: String) {
        val t = text(this, title.uppercase(), 10.5f, C.dim, true).apply {
            letterSpacing = 0.14f
            setPadding(0, dp(20f), 0, dp(8f))
        }
        form.addView(t)
    }

    private fun fieldLabel(s: String): TextView = text(this, s, 12.5f, C.muted, true).apply {
        setPadding(dp(2f), dp(10f), 0, dp(5f))
    }

    private fun hint(s: String): TextView = text(this, s, 11f, C.dim).apply {
        setPadding(dp(2f), dp(5f), 0, dp(2f))
    }

    private fun rowValue(value: String): TextView = text(this, value, 14.5f, C.text).apply {
        background = rounded(this@AgentEditActivity, C.raised, 12f, 1f, C.line)
        setPadding(dp(13f), dp(12f), dp(13f), dp(12f))
        isClickable = true
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private fun refreshModelRows() {
        providerRow.text = Catalog.providerName(this, agent.provider) + "   \u203A"
        val m = Catalog.model(this, agent.provider, agent.model)
        val extra = if (m == null) "" else buildString {
            append("   ")
            if (m.isFree) append("gratis · ")
            append(m.ctxLabel()).append(" ctx")
            if (!m.tool) append(" · sin tools")
        }
        modelRow.text = Catalog.modelName(this, agent.provider, agent.model) + extra + "   \u203A"
        if (baseField.text.isBlank()) baseField.setText(Catalog.guessBaseUrl(this, agent.provider))
    }

    private fun chooseProvider() {
        val providers = Catalog.providers(this)
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Proveedor") {
            providers.forEach { p ->
                val free = p.models.count { it.isFree }
                val row = LinearLayout(this@AgentEditActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, if (p.id == agent.provider) C.accentSoft else C.surface, 12f))
                    setPadding(dp(10f), dp(11f), dp(10f), dp(11f))
                    isClickable = true
                    setOnClickListener {
                        agent.provider = p.id
                        if (p.api.isNotBlank()) agent.baseUrl = p.api
                        val pick = p.models.firstOrNull { it.tool && it.isFree }
                            ?: p.models.firstOrNull { it.tool }
                            ?: p.models.firstOrNull()
                        if (pick != null) agent.model = pick.id
                        baseField.setText(agent.baseUrl)
                        refreshModelRows()
                        dialog?.dismiss()
                    }
                }
                col(row, p.name, "$free gratis · ${p.models.size} modelos")
                if (p.id == agent.provider) row.addView(text(this@AgentEditActivity, "\u2713", 16f, C.accent))
                addView(row)
                addView(spacer(this@AgentEditActivity, 6f))
            }
            addView(spacer(this@AgentEditActivity, 8f))
            addView(menuRowSimple("\u2699  Proveedor personalizado") {
                agent.provider = "custom"
                agent.baseUrl = ""
                baseField.setText("")
                refreshModelRows()
                dialog?.dismiss()
            })
        }
    }

    private fun chooseModel() {
        val prov = Catalog.provider(this, agent.provider)
        if (prov == null) {
            var dialog: android.app.Dialog? = null
            dialog = sheet(this, "Modelo personalizado") {
                addView(text(this@AgentEditActivity, "Escribe el ID exacto del modelo que acepta tu servidor compatible con OpenAI.", 13f, C.muted))
                addView(spacer(this@AgentEditActivity, 8f))
                val field = input(this@AgentEditActivity, "p. ej. llama3.1:8b", agent.model)
                addView(field)
                addView(spacer(this@AgentEditActivity, 10f))
                val row = LinearLayout(this@AgentEditActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
                row.addView(ghostButton(this@AgentEditActivity, "Cancelar") { dialog?.dismiss() })
                row.addView(View(this@AgentEditActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
                row.addView(primaryButton(this@AgentEditActivity, "Usar modelo") {
                    val id = field.text.toString().trim()
                    if (id.isEmpty()) {
                        toast(this@AgentEditActivity, "Escribe un ID de modelo")
                    } else {
                        agent.model = id
                        refreshModelRows()
                        dialog?.dismiss()
                    }
                })
                addView(row)
            }
            return
        }
        var dialog: android.app.Dialog? = null
        fun buildList(host: LinearLayout, query: String) {
            host.removeAllViews()
            val q = query.trim().lowercase()
            val models = prov.models.filter {
                q.isBlank() || it.id.lowercase().contains(q) || it.name.lowercase().contains(q)
            }.sortedWith(compareByDescending<Catalog.Model> { it.isFree }.thenBy { it.name.lowercase() })
            if (models.isEmpty()) {
                host.addView(text(this, "Sin resultados", 13f, C.dim).apply { setPadding(dp(6f), dp(10f), 0, 0) })
                return
            }
            models.forEach { m ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, if (m.id == agent.model) C.accentSoft else C.surface, 10f))
                    setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                    isClickable = true
                    setOnClickListener {
                        agent.model = m.id
                        refreshModelRows()
                        dialog?.dismiss()
                    }
                }
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 0, dp(8f), 0)
                }
                val tags = buildString {
                    if (m.isFree) append("GRATIS ")
                    if (!m.tool) append("SIN TOOLS ")
                    if (m.vision) append("VISIÓN ")
                    append("${m.ctxLabel()} ctx")
                }
                col.addView(text(this, m.name, 14f, C.text, true))
                col.addView(text(this, tags, 10.5f, if (m.isFree) C.green else C.dim))
                row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (m.id == agent.model) row.addView(text(this, "\u2713", 15f, C.accent))
                host.addView(row)
                host.addView(spacer(this@AgentEditActivity, 4f))
            }
        }
        dialog = sheet(this, "Modelo · ${prov.name}") {
            val search = input(this@AgentEditActivity, "Buscar modelo…", "")
            addView(search)
            addView(spacer(this@AgentEditActivity, 8f))
            val host = LinearLayout(this@AgentEditActivity).apply { orientation = LinearLayout.VERTICAL }
            val scroll = ScrollView(this@AgentEditActivity)
            scroll.addView(host)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380f)))
            buildList(host, "")
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                    buildList(host, s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
    }

    private fun renderMcp() {
        mcpHost.removeAllViews()
        if (agent.mcp.isEmpty()) {
            mcpHost.addView(text(this, "Sin servidores MCP configurados.", 12.5f, C.dim))
            return
        }
        agent.mcp.forEachIndexed { index, s ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(this@AgentEditActivity, C.surface, 12f, 1f, C.line)
                setPadding(dp(12f), dp(10f), dp(8f), dp(10f))
                isClickable = true
                setOnClickListener { editMcp(index) }
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, dp(8f), 0)
            }
            col.addView(text(this, s.name.ifBlank { "MCP" }, 13.5f, C.text, true))
            col.addView(text(this, s.url, 10.5f, C.dim).apply { maxLines = 1 })
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text(this, "\u2715", 15f, C.red).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
                setOnClickListener {
                    confirm(this@AgentEditActivity, "Quitar MCP", "Se quitará ${s.name} de este agente.", "Quitar", true) {
                        agent.mcp.removeAt(index)
                        renderMcp()
                    }
                }
            })
            mcpHost.addView(row)
            mcpHost.addView(spacer(this, 7f))
        }
    }

    private fun editMcp(index: Int) {
        val existing = if (index >= 0) agent.mcp[index] else McpServer()
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, if (index >= 0) "Editar MCP" else "Nuevo servidor MCP") {
            addView(fieldLabel("Nombre"))
            val name = input(this@AgentEditActivity, "mi-servidor", existing.name)
            addView(name)
            addView(fieldLabel("URL (Streamable HTTP)"))
            val url = input(this@AgentEditActivity, "https://…/mcp", existing.url)
            addView(url)
            addView(fieldLabel("Cabeceras (JSON, opcional)"))
            val headers = input(this@AgentEditActivity, "{\"Authorization\":\"Bearer …\"}", existing.headers, multiline = true)
            addView(headers)
            addView(hint("Se enviarán en cada petición al servidor MCP."))
            addView(spacer(this@AgentEditActivity, 12f))
            val row = LinearLayout(this@AgentEditActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
            row.addView(ghostButton(this@AgentEditActivity, "Cancelar") { dialog?.dismiss() })
            row.addView(View(this@AgentEditActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            row.addView(primaryButton(this@AgentEditActivity, "Guardar") {
                val s = McpServer(name.text.toString().trim(), url.text.toString().trim(), headers.text.toString().trim())
                if (s.url.isBlank()) {
                    toast(this@AgentEditActivity, "La URL es obligatoria")
                } else {
                    if (index >= 0) agent.mcp[index] = s else agent.mcp.add(s)
                    renderMcp()
                    dialog?.dismiss()
                }
            })
            addView(row)
        }
    }

    private fun showWorkspace(path: String) {
        val ws = Store.workspace(agent.id)
        val dir = if (path.isBlank()) ws else java.io.File(ws, path)
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Workspace") {
            addView(text(this@AgentEditActivity, dir.absolutePath, 10.5f, C.dim, mono = true))
            addView(spacer(this@AgentEditActivity, 8f))
            if (path.isNotBlank()) {
                addView(accentButton(this@AgentEditActivity, "\u2190 Volver") { dialog?.dismiss(); showWorkspace("") })
                addView(spacer(this@AgentEditActivity, 6f))
            }
            val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
            if (files.isEmpty()) addView(text(this@AgentEditActivity, "(vacío)", 12.5f, C.dim))
            files.take(100).forEach { f ->
                val label = (if (f.isDirectory) "\uD83D\uDCC1  " else "\uD83D\uDCC4  ") + f.name
                addView(text(this@AgentEditActivity, label, 13.5f, C.text).apply {
                    setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
                    isClickable = true
                    setOnClickListener {
                        if (f.isDirectory) {
                            dialog?.dismiss()
                            showWorkspace(f.relativeTo(ws).path)
                        } else {
                            dialog?.dismiss()
                            try {
                                val content = f.readText().take(20000)
                                sheet(this@AgentEditActivity, f.name) {
                                    addView(text(this@AgentEditActivity, content.ifBlank { "(vacío)" }, 11.5f, C.text, mono = true).apply {
                                        setTextIsSelectable(true)
                                    })
                                }
                            } catch (e: Exception) {
                                toast(this@AgentEditActivity, "No se pudo leer")
                            }
                        }
                    }
                })
            }
        }
    }

    private fun col(parent: LinearLayout, title: String, sub: String) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(8f), 0)
        }
        c.addView(text(this, title, 14f, C.text, true))
        c.addView(text(this, sub, 11f, C.dim))
        parent.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun menuRowSimple(label: String, onClick: () -> Unit): View =
        text(this, label, 14f, C.text).apply {
            background = ripple(this@AgentEditActivity, rounded(this@AgentEditActivity, C.surface, 12f))
            setPadding(dp(10f), dp(12f), dp(10f), dp(12f))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun saveAndExit() {
        val name = nameField.text.toString().trim()
        if (name.isEmpty()) {
            toast(this, "Ponle un nombre al agente")
            return
        }
        val base = baseField.text.toString().trim()
        if (agent.provider == "custom" && base.isEmpty()) {
            toast(this, "Escribe la URL base del proveedor")
            return
        }
        agent.name = name
        agent.emoji = emojiField.text.toString().ifBlank { "\uD83E\uDD16" }.take(4)
        agent.color = color
        agent.apiKey = keyField.text.toString().trim()
        agent.baseUrl = base.ifBlank { Catalog.guessBaseUrl(this, agent.provider) }
        agent.systemPrompt = promptField.text.toString()
        agent.temperature = tempField.text.toString().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
        agent.maxTokens = tokensField.text.toString().toIntOrNull()?.coerceIn(64, 1_000_000) ?: 4096
        Store.upsert(agent)
        toast(this, "Guardado")
        finish()
    }

    @Deprecated("Compatibilidad")
    override fun onBackPressed() {
        saveAndExit()
    }
}
