package com.bjzr.enjambre

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

class ChatActivity : Activity() {
    private lateinit var agent: Agent
    private lateinit var history: MutableList<ChatMsg>
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendBtn: TextView
    private lateinit var nameView: TextView
    private lateinit var modelView: TextView
    private lateinit var banner: LinearLayout
    private lateinit var status: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var runner: AgentRunner? = null
    private var streaming = false
    private var lastError: String? = null

    private var liveBubble: LinearLayout? = null
    private var liveText: TextView? = null
    private var liveReasoning: TextView? = null
    private val liveSb = StringBuilder()
    private val reasoningSb = StringBuilder()
    @Volatile
    private var flushScheduled = false

    private val flushRunnable = Runnable {
        flushScheduled = false
        ensureLive()
        val s = synchronized(liveSb) { liveSb.toString() }
        liveText?.text = Markdown.render(this, if (s.isEmpty()) "…" else s + "▍")
        scrollBottom()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("agentId") ?: run { finish(); return }
        agent = Store.getAgent(id) ?: run { finish(); return }
        history = Store.loadChat(id)
        setupWindow(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
        }
        root.addView(buildHeader())

        status = text(this, "", 11.5f, C.accent).apply {
            visibility = View.GONE
            setPadding(dp(18f), dp(2f), dp(18f), dp(4f))
        }
        root.addView(status)

        banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(this@ChatActivity, C.redSoft, 12f, 1f, C.red)
            setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
            visibility = View.GONE
        }
        val bannerText = text(this, "", 12f, C.text).apply { maxLines = 2 }
        banner.addView(bannerText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        banner.addView(text(this, "Configurar", 12f, C.red, true).apply {
            setPadding(dp(8f), 0, 0, 0)
            setOnClickListener { editAgent() }
        })
        val bannerWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(0f), dp(12f), dp(6f))
            addView(banner)
        }
        root.addView(bannerWrap)
        banner.tag = bannerText

        scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(6f), dp(12f), dp(12f))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(buildInputBar())
        setContentView(root)

        updateBanner()
        renderAll()
        refreshHeader()
    }

    override fun onResume() {
        super.onResume()
        if (streaming) return
        val fresh = Store.getAgent(agent.id) ?: run { finish(); return }
        agent = fresh
        refreshHeader()
        updateBanner()
    }

    override fun onDestroy() {
        runner?.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), statusBarHeight() + dp(8f), dp(12f), dp(8f))
        }
        header.addView(text(this, "\u2039", 30f, C.text).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40f), dp(40f))
            setOnClickListener { finish() }
        })
        val avatar = text(this, agent.emoji, 18f).apply {
            gravity = Gravity.CENTER
            background = rounded(this@ChatActivity, Templates.colorFor(agent.color), 12f)
            layoutParams = LinearLayout.LayoutParams(dp(38f), dp(38f))
        }
        header.addView(avatar)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), 0, dp(6f), 0)
        }
        nameView = text(this, agent.name, 15.5f, C.text, true).apply { maxLines = 1 }
        modelView = text(this, "", 10.5f, C.dim).apply { maxLines = 1 }
        col.addView(nameView)
        col.addView(modelView)
        header.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(text(this, "\u22EE", 22f, C.muted).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40f), dp(40f))
            setOnClickListener { showChatMenu() }
        })
        return header
    }

    private fun buildInputBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(dp(10f), dp(8f), dp(10f), dp(12f))
            setBackgroundColor(C.bg)
        }
        input = EditText(this).apply {
            hint = "Escribe un mensaje…"
            textSize = 15f
            setTextColor(C.text)
            setHintTextColor(C.dim)
            background = rounded(this@ChatActivity, C.raised, 22f, 1f, C.line)
            setPadding(dp(15f), dp(11f), dp(15f), dp(11f))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            gravity = Gravity.CENTER_VERTICAL
            minLines = 1
            maxLines = 5
        }
        bar.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sendBtn = text(this, "\u2191", 22f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = ripple(this@ChatActivity, rounded(this@ChatActivity, C.accent, 999f))
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f)).apply { leftMargin = dp(8f) }
            setOnClickListener { onSend() }
        }
        bar.addView(sendBtn)
        return bar
    }

    private fun refreshHeader() {
        nameView.text = agent.name
        val prov = Catalog.providerName(this, agent.provider)
        val model = Catalog.modelName(this, agent.provider, agent.model)
        val tokens = if (agent.totalTokens > 0) " · ${formatTokens(agent.totalTokens)} tok" else ""
        modelView.text = "$prov · $model$tokens"
    }

    private fun updateBanner() {
        val missing = agent.apiKey.isBlank() && agent.provider != "custom"
        banner.visibility = if (missing) View.VISIBLE else View.GONE
        (banner.tag as? TextView)?.text = "Este agente no tiene clave API. Añádela para conversar."
    }

    private fun scrollBottom() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private val hideStatus = Runnable { status.visibility = View.GONE }

    private fun showStatus(msg: String) {
        status.text = msg
        status.visibility = View.VISIBLE
        handler.removeCallbacks(hideStatus)
        handler.postDelayed(hideStatus, 6000)
    }

    private fun onSend() {
        if (streaming) {
            runner?.cancel()
            showStatus("Deteniendo…")
            return
        }
        val txt = input.text.toString().trim()
        if (txt.isEmpty()) return
        if (agent.apiKey.isBlank() && agent.provider != "custom") {
            showStatus("Añade una clave API a este agente")
            editAgent()
            return
        }
        lastError = null
        synchronized(history) {
            history.add(ChatMsg("user", txt))
            Store.saveChat(agent.id, history)
        }
        input.setText("")
        renderAll()
        startRun()
    }

    private fun startRun() {
        streaming = true
        liveSb.setLength(0)
        reasoningSb.setLength(0)
        updateSendButton()
        val r = AgentRunner(this, agent, history, listener)
        runner = r
        r.start()
    }

    private val listener = object : AgentRunner.Listener {
        override fun onRoundStart() {
            handler.post {
                synchronized(liveSb) { liveSb.setLength(0) }
                synchronized(reasoningSb) { reasoningSb.setLength(0) }
                liveBubble = null
                liveText = null
                liveReasoning = null
            }
        }

        override fun onDelta(text: String) {
            synchronized(liveSb) { liveSb.append(text) }
            if (!flushScheduled) {
                flushScheduled = true
                handler.postDelayed(flushRunnable, 70)
            }
        }

        override fun onReasoning(text: String) {
            synchronized(reasoningSb) { reasoningSb.append(text) }
            handler.post {
                ensureLive()
                val r = synchronized(reasoningSb) { reasoningSb.toString() }
                liveReasoning?.visibility = View.VISIBLE
                liveReasoning?.text = "Pensando… " + r.takeLast(600)
            }
        }

        override fun onNotice(text: String) {
            handler.post { showStatus(text) }
        }

        override fun onUsage(total: Long) {
            handler.post {
                agent.totalTokens += total
                refreshHeader()
            }
        }

        override fun onToolStart(call: ToolCall, display: String) {
            handler.post {
                ensureLive()
                val r = liveReasoning
                if (r != null) {
                    r.visibility = View.GONE
                }
                showStatus("\uD83D\uDD27 $display")
            }
        }

        override fun onToolEnd(call: ToolCall, display: String, result: String, ok: Boolean) {
            handler.post {
                showStatus((if (ok) "\u2713 " else "\u2717 ") + display)
                renderAll()
            }
        }

        override fun onTurnComplete(turn: AssistantTurn) {
            handler.post {
                renderAll()
                synchronized(liveSb) { liveSb.setLength(0) }
                synchronized(reasoningSb) { reasoningSb.setLength(0) }
            }
        }

        override fun onFinished() {
            handler.post {
                streaming = false
                runner = null
                agent = Store.getAgent(agent.id) ?: agent
                updateSendButton()
                renderAll()
                refreshHeader()
                synchronized(history) { Store.saveChat(agent.id, history) }
            }
        }

        override fun onError(message: String) {
            handler.post {
                lastError = message
                streaming = false
                updateSendButton()
                renderAll()
            }
        }
    }

    private fun updateSendButton() {
        if (streaming) {
            sendBtn.text = "\u25A0"
            sendBtn.textSize = 15f
            sendBtn.background = ripple(this, rounded(this, C.red, 999f))
        } else {
            sendBtn.text = "\u2191"
            sendBtn.textSize = 22f
            sendBtn.background = ripple(this, rounded(this, C.accent, 999f))
        }
    }

    private fun ensureLive() {
        if (liveBubble != null) return
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(this@ChatActivity, C.surface, 16f, 1f, C.line)
            setPadding(dp(13f), dp(11f), dp(13f), dp(11f))
        }
        val reason = text(this, "", 11.5f, C.dim).apply {
            visibility = View.GONE
            setPadding(0, 0, 0, dp(6f))
        }
        val tv = text(this, "…", 15f, C.text).apply {
            movementMethod = LinkMovementMethod.getInstance()
        }
        bubble.addView(reason)
        bubble.addView(tv)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(0, dp(4f), 0, dp(4f))
            addView(bubble, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                width = (resources.displayMetrics.widthPixels * 0.92f).toInt()
            })
        }
        content.addView(wrap)
        liveBubble = bubble
        liveText = tv
        liveReasoning = reason
        scrollBottom()
    }

    private fun renderAll() {
        content.removeAllViews()
        liveBubble = null
        liveText = null
        liveReasoning = null
        val snapshot = synchronized(history) { history.toList() }
        if (snapshot.isEmpty()) {
            content.addView(emptyChat())
            return
        }
        val results = HashMap<String, ChatMsg>()
        snapshot.forEach { if (it.role == "tool") results[it.toolCallId] = it }
        for (m in snapshot) {
            when (m.role) {
                "user" -> content.addView(userBubble(m.content))
                "assistant" -> content.addView(assistantBubble(m, results))
            }
        }
        lastError?.let { content.addView(errorBubble(it)) }
        scrollBottom()
    }

    private fun emptyChat(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(38f), dp(10f), dp(10f))
        }
        box.addView(text(this, agent.emoji, 42f).apply { gravity = Gravity.CENTER })
        box.addView(spacer(this, 8f))
        box.addView(text(this, "Habla con ${agent.name}", 19f, C.text, true).apply { gravity = Gravity.CENTER })
        box.addView(spacer(this, 4f))
        box.addView(text(this, "Puede usar sus herramientas, recordar esta conversación y trabajar en su workspace.", 13f, C.muted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12f), 0, dp(12f), 0)
        })
        box.addView(spacer(this, 18f))
        val suggestions = listOf(
            "\u00BFQu\u00E9 puedes hacer?",
            "Busca en la web las noticias de hoy",
            "Crea un archivo con ideas para un proyecto"
        )
        suggestions.forEach { s ->
            box.addView(pill(this, s, C.text, C.raised, 13f) {
                input.setText(s)
                onSend()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            })
            box.addView(spacer(this, 6f))
        }
        return box
    }

    private fun userBubble(textValue: String): View {
        val bubble = text(this, Markdown.render(this, textValue), 15f, C.text).apply {
            background = rounded(this@ChatActivity, C.accentSoft, 16f, 1f, C.accent)
            setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
            movementMethod = LinkMovementMethod.getInstance()
            maxWidth = (resources.displayMetrics.widthPixels * 0.84f).toInt()
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            setPadding(0, dp(4f), 0, dp(4f))
            addView(bubble)
        }
    }

    private fun assistantBubble(m: ChatMsg, results: Map<String, ChatMsg>): View {
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(this@ChatActivity, C.surface, 16f, 1f, C.line)
            setPadding(dp(13f), dp(11f), dp(13f), dp(11f))
        }
        if (m.reasoning.isNotBlank()) {
            val body = text(this, m.reasoning, 11.5f, C.dim).apply {
                visibility = View.GONE
                setPadding(0, dp(4f), 0, dp(6f))
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            bubble.addView(text(this, "\u25B8 Razonamiento", 11.5f, C.dim, true).apply {
                setPadding(0, 0, 0, dp(2f))
                setOnClickListener {
                    body.visibility = if (body.visibility == View.GONE) View.VISIBLE else View.GONE
                }
            })
            bubble.addView(body)
        }
        if (m.content.isNotBlank()) {
            bubble.addView(text(this, Markdown.render(this, m.content), 15f, C.text).apply {
                movementMethod = LinkMovementMethod.getInstance()
            })
        } else if (m.toolCalls.isEmpty()) {
            bubble.addView(text(this, "(sin respuesta)", 13f, C.dim))
        }
        if (m.toolCalls.isNotEmpty()) {
            val tools = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, if (m.content.isBlank()) dp(0f) else dp(7f), 0, 0)
            }
            m.toolCalls.forEach { call ->
                val result = results[call.id]
                val ok = result != null && !result.content.startsWith("ERROR")
                val icon = when {
                    result == null -> "\u23F3"
                    ok -> "\u2713"
                    else -> "\u2717"
                }
                val color = when {
                    result == null -> C.dim
                    ok -> C.green
                    else -> C.red
                }
                val row = text(this, "$icon  ${call.name}", 11.5f, color, true, mono = true).apply {
                    background = rounded(this@ChatActivity, C.raised, 9f)
                    setPadding(dp(9f), dp(6f), dp(9f), dp(6f))
                    setOnClickListener { showToolDialog(call, result) }
                }
                tools.addView(row)
                tools.addView(spacer(this, 4f))
            }
            bubble.addView(tools)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(0, dp(4f), 0, dp(4f))
            addView(bubble, LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun errorBubble(message: String): View {
        val b = text(this, "\u26A0\uFE0F  $message", 13f, C.red).apply {
            background = rounded(this@ChatActivity, C.redSoft, 14f, 1f, C.red)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            setTextIsSelectable(true)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6f), 0, dp(6f))
            addView(b)
        }
    }

    private fun showToolDialog(call: ToolCall, result: ChatMsg?) {
        sheet(this, call.name) {
            addView(text(this@ChatActivity, "Argumentos", 11.5f, C.dim, true))
            addView(text(this@ChatActivity, pretty(call.args), 11f, C.text, mono = true).apply { setTextIsSelectable(true) })
            addView(spacer(this@ChatActivity, 10f))
            addView(text(this@ChatActivity, "Resultado", 11.5f, C.dim, true))
            val tv = text(this@ChatActivity, result?.content ?: "⏳ Pendiente", 11f, if (result == null) C.dim else C.text, mono = true).apply {
                setTextIsSelectable(true)
            }
            val sc = ScrollView(this@ChatActivity)
            sc.addView(tv)
            addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(280f)))
        }
    }

    private fun pretty(s: String): String = try {
        JSONObject(s).toString(2)
    } catch (_: Exception) {
        try {
            JSONArray(s).toString(2)
        } catch (_: Exception) {
            s
        }
    }

    private fun showChatMenu() {
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, agent.emoji + "  " + agent.name) {
            addView(menuRow("\u270F\uFE0F", "Editar agente") { dialog?.dismiss(); editAgent() })
            addView(menuRow("\uD83E\uDDF9", "Nuevo chat") {
                dialog?.dismiss()
                confirm(this@ChatActivity, "Nuevo chat", "Se borrará el historial visible de este agente. Los archivos de su workspace se conservan.", "Empezar de cero", true) {
                    Store.clearChat(agent.id)
                    synchronized(history) { history.clear() }
                    lastError = null
                    renderAll()
                    showStatus("Historial borrado")
                }
            })
            addView(menuRow("\u21EA", "Exportar conversación") { dialog?.dismiss(); exportChat() })
            addView(menuRow("\uD83D\uDCC1", "Workspace") { dialog?.dismiss(); showWorkspace() })
        }
    }

    private fun menuRow(icon: String, label: String, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(13f), dp(4f), dp(13f))
            isClickable = true
            background = ripple(this@ChatActivity, rounded(this@ChatActivity, C.surface, 12f))
            setOnClickListener { onClick() }
            addView(text(this@ChatActivity, icon, 16f))
            addView(text(this@ChatActivity, label, 15f, C.text).apply { setPadding(dp(12f), 0, 0, 0) })
        }

    private fun exportChat() {
        val arr = JSONArray()
        synchronized(history) {
            history.forEach { arr.put(it.toJson()) }
        }
        val json = arr.toString(2)
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Exportar conversación") {
            val tv = text(this@ChatActivity, json, 10.5f, C.text, mono = true).apply {
                setTextIsSelectable(true)
                background = rounded(this@ChatActivity, C.raised, 10f, 1f, C.line)
                setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            }
            val sc = ScrollView(this@ChatActivity)
            sc.addView(tv)
            addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260f)))
            addView(spacer(this@ChatActivity, 10f))
            val row = LinearLayout(this@ChatActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(accentButton(this@ChatActivity, "Copiar") {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("chat", json))
                toast(this@ChatActivity, "Conversación copiada")
            })
            row.addView(View(this@ChatActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            row.addView(ghostButton(this@ChatActivity, "Compartir") {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_TEXT, json)
                }
                startActivity(Intent.createChooser(i, "Compartir conversación"))
            })
            addView(row)
        }
    }

    private fun showWorkspace() {
        val ws = Store.workspace(agent.id)
        sheet(this, "Workspace de ${agent.name}") {
            addView(text(this@ChatActivity, ws.absolutePath, 10.5f, C.dim, mono = true))
            addView(spacer(this@ChatActivity, 8f))
            val files = ws.listFiles()?.sortedBy { it.name.lowercase() } ?: emptyList()
            if (files.isEmpty()) addView(text(this@ChatActivity, "Todavía no hay archivos. Pídele al agente que cree uno.", 12.5f, C.dim))
            files.forEach { f ->
                addView(text(this@ChatActivity, (if (f.isDirectory) "\uD83D\uDCC1  " else "\uD83D\uDCC4  ") + f.name, 13.5f, C.text).apply {
                    setPadding(dp(4f), dp(9f), dp(4f), dp(9f))
                })
            }
        }
    }

    private fun editAgent() {
        startActivity(Intent(this, AgentEditActivity::class.java).putExtra("agentId", agent.id))
    }
}
