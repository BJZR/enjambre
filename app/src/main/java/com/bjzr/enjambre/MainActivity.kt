package com.bjzr.enjambre

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var listHost: LinearLayout
    private lateinit var subtitle: TextView
    private lateinit var root: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupWindow(this)
        root = FrameLayout(this)
        root.setBackgroundColor(C.bg)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18f), statusBarHeight() + dp(16f), dp(18f), dp(12f))
        }
        val logo = text(this, "\uD83D\uDC1D", 24f).apply {
            gravity = Gravity.CENTER
            background = rounded(this@MainActivity, C.accentSoft, 15f, 1f, C.line)
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
        }
        header.addView(logo)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), 0, 0, 0)
        }
        titles.addView(text(this, "Enjambre", 25f, C.text, true))
        subtitle = text(this, "", 12.5f, C.muted)
        titles.addView(subtitle)
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val more = text(this, "\u22EE", 24f, C.muted).apply {
            gravity = Gravity.CENTER
            background = ripple(this@MainActivity, rounded(this@MainActivity, C.surface, 14f, 1f, C.line))
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f))
            setOnClickListener { showMenu() }
        }
        header.addView(more)
        content.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        listHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(4f), dp(14f), dp(96f))
        }
        scroll.addView(listHost, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val fab = text(this, "\uFF0B", 28f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = ripple(this@MainActivity, rounded(this@MainActivity, C.accent, 999f), 0x55FFFFFF)
            elevation = dp(8f).toFloat()
            layoutParams = FrameLayout.LayoutParams(dp(60f), dp(60f), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(20f)
                bottomMargin = dp(26f)
            }
            setOnClickListener { showCreate() }
        }
        root.addView(fab)
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val agents = Store.agents()
        subtitle.text = when (agents.size) {
            0 -> "Sin agentes todavía"
            1 -> "1 agente en este dispositivo"
            else -> "${agents.size} agentes en este dispositivo"
        }
        listHost.removeAllViews()
        if (agents.isEmpty()) {
            listHost.addView(emptyState())
            return
        }
        agents.sortedByDescending { it.createdAt }.forEach { agent ->
            listHost.addView(agentCard(agent))
            listHost.addView(spacer(this, 10f))
        }
        listHost.addView(spacer(this, 8f))
        val note = text(
            this,
            "Todo corre en tu teléfono. Cada agente tiene su propia clave, modelo y memoria.",
            12f, C.dim
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        }
        listHost.addView(note)
    }

    private fun emptyState(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(this@MainActivity, C.surface, 20f, 1f, C.line)
            setPadding(dp(22f), dp(34f), dp(22f), dp(30f))
        }
        box.addView(text(this, "\uD83D\uDC1D", 40f).apply { gravity = Gravity.CENTER })
        box.addView(spacer(this, 10f))
        box.addView(text(this, "Crea tu primer agente", 20f, C.text, true).apply { gravity = Gravity.CENTER })
        box.addView(spacer(this, 6f))
        box.addView(
            text(
                this,
                "Cada agente es independiente: su clave API, modelo, prompt, herramientas y memoria. Crea todos los que quieras.",
                14f, C.muted
            ).apply { gravity = Gravity.CENTER }
        )
        box.addView(spacer(this, 18f))
        val btn = primaryButton(this, "Nuevo agente") { showCreate() }
        box.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })
        return box
    }

    private fun agentCard(agent: Agent): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ripple(this@MainActivity, rounded(this@MainActivity, C.surface, 18f, 1f, C.line))
            setPadding(dp(13f), dp(13f), dp(13f), dp(13f))
            isClickable = true
            setOnClickListener { openChat(agent.id) }
            setOnLongClickListener { showAgentMenu(agent); true }
        }
        val avatar = text(this, agent.emoji, 22f).apply {
            gravity = Gravity.CENTER
            background = rounded(this@MainActivity, Templates.colorFor(agent.color), 15f)
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
        }
        card.addView(avatar)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), 0, dp(8f), 0)
        }
        val nameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nameRow.addView(text(this, agent.name, 16.5f, C.text, true).apply { maxLines = 1 })
        val model = Catalog.model(this@MainActivity, agent.provider, agent.model)
        if (model != null && model.isFree) {
            nameRow.addView(View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
            nameRow.addView(
                text(this, "GRATIS", 9.5f, C.green, true).apply {
                    background = rounded(this@MainActivity, C.greenSoft, 999f)
                    setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                }
            )
        }
        col.addView(nameRow)
        col.addView(text(this, modelLine(agent), 11.5f, C.dim).apply { maxLines = 1 })
        val preview = agent.lastMessage.ifBlank { "Toca para conversar" }
        col.addView(text(this, preview, 12.5f, C.muted).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(3f), 0, 0)
        })
        card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(text(this, "\u203A", 22f, C.dim).apply { gravity = Gravity.CENTER })
        return card
    }

    private fun modelLine(agent: Agent): String {
        val prov = Catalog.providerName(this, agent.provider)
        val model = Catalog.modelName(this, agent.provider, agent.model)
        val tokens = if (agent.totalTokens > 0) " · ${formatTokens(agent.totalTokens)} tok" else ""
        return "$prov · $model$tokens"
    }

    private fun openChat(id: String) {
        startActivity(Intent(this, ChatActivity::class.java).putExtra("agentId", id))
    }

    private fun openEditor(id: String) {
        startActivity(Intent(this, AgentEditActivity::class.java).putExtra("agentId", id))
    }

    private fun showCreate() {
        var template = "general"
        var dialog: android.app.Dialog? = null
        val d = sheet(this, "Nuevo agente") {
            addView(text(this@MainActivity, "Ponle un nombre y elige un punto de partida.", 13.5f, C.muted))
            addView(spacer(this@MainActivity, 10f))
            val name = input(this@MainActivity, "Nombre del agente", "")
            addView(name)
            addView(spacer(this@MainActivity, 14f))
            addView(text(this@MainActivity, "PLANTILLA", 10.5f, C.dim).apply { letterSpacing = 0.12f })
            addView(spacer(this@MainActivity, 8f))
            val chips = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            val chipViews = mutableListOf<Pair<String, TextView>>()
            Templates.all.forEach { t ->
                val chip = text(this@MainActivity, "${t.emoji}  ${t.name}", 14f, C.text, true).apply {
                    background = rounded(this@MainActivity, if (t.id == template) C.accentSoft else C.raised, 12f, 1f, if (t.id == template) C.accent else C.line)
                    setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
                    isClickable = true
                    setOnClickListener {
                        template = t.id
                        chipViews.forEach { (id, v) ->
                            val sel = id == template
                            v.background = rounded(this@MainActivity, if (sel) C.accentSoft else C.raised, 12f, 1f, if (sel) C.accent else C.line)
                        }
                        contentDescription = t.desc
                    }
                }
                val desc = text(this@MainActivity, t.desc, 11.5f, C.dim).apply {
                    setPadding(dp(13f), dp(2f), dp(13f), dp(8f))
                }
                chips.addView(chip)
                chips.addView(desc)
                chipViews.add(t.id to chip)
            }
            addView(chips)
            addView(spacer(this@MainActivity, 14f))
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            row.addView(ghostButton(this@MainActivity, "Cancelar") { dialog?.dismiss() })
            row.addView(View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            row.addView(primaryButton(this@MainActivity, "Crear agente") {
                val a = Templates.create(template, name.text.toString(), Store.agents().size)
                Store.upsert(a)
                dialog?.dismiss()
                refresh()
                openEditor(a.id)
            })
            addView(row)
        }
        dialog = d
    }

    private fun showAgentMenu(agent: Agent) {
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, agent.emoji + "  " + agent.name) {
            addView(menuRow("\u270F\uFE0F", "Editar agente") { dialog?.dismiss(); openEditor(agent.id) })
            addView(menuRow("\u29C9", "Duplicar") {
                dialog?.dismiss()
                val copy = agent.copyAsNew()
                Store.upsert(copy)
                refresh()
                toast(this@MainActivity, "Agente duplicado")
            })
            addView(menuRow("\u21EA", "Exportar JSON") { dialog?.dismiss(); showExport(agent) })
            addView(menuRow("\uD83D\uDDD1", "Borrar agente", true) {
                dialog?.dismiss()
                confirm(this@MainActivity, "Borrar ${agent.name}", "Se borrarán su memoria, su workspace y su configuración. Esta acción no se puede deshacer.", "Borrar", true) {
                    Store.deleteAgent(agent.id)
                    refresh()
                    toast(this@MainActivity, "Agente borrado")
                }
            })
        }
    }

    private fun showExport(agent: Agent) {
        val json = Store.exportAgent(agent)
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Exportar agente") {
            addView(text(this@MainActivity, "Copia este JSON para respaldarlo o compartirlo. Incluye tu clave API: ten cuidado.", 13f, C.muted))
            addView(spacer(this@MainActivity, 8f))
            val tv = text(this@MainActivity, json, 11f, C.text, mono = true).apply {
                background = rounded(this@MainActivity, C.raised, 10f, 1f, C.line)
                setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                setTextIsSelectable(true)
            }
            val sc = ScrollView(this@MainActivity)
            sc.addView(tv)
            addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240f)))
            addView(spacer(this@MainActivity, 10f))
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(accentButton(this@MainActivity, "Copiar") {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("agente", json))
                toast(this@MainActivity, "JSON copiado")
            })
            row.addView(View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            row.addView(ghostButton(this@MainActivity, "Compartir") {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_TEXT, json)
                }
                startActivity(Intent.createChooser(i, "Compartir agente"))
            })
            addView(row)
        }
    }

    private fun showImport() {
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Importar agente") {
            addView(text(this@MainActivity, "Pega el JSON exportado de otro agente. Se creará como un agente nuevo.", 13f, C.muted))
            addView(spacer(this@MainActivity, 8f))
            val field = input(this@MainActivity, "{ … }", "", multiline = true)
            addView(field)
            addView(spacer(this@MainActivity, 10f))
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            row.addView(ghostButton(this@MainActivity, "Cancelar") { dialog?.dismiss() })
            row.addView(View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(8f), 1) })
            row.addView(primaryButton(this@MainActivity, "Importar") {
                val a = Store.importAgent(field.text.toString())
                if (a == null) {
                    toast(this@MainActivity, "JSON no válido")
                } else {
                    dialog?.dismiss()
                    refresh()
                    toast(this@MainActivity, "Agente importado")
                    openEditor(a.id)
                }
            })
            addView(row)
        }
    }

    private fun showMenu() {
        var dialog: android.app.Dialog? = null
        dialog = sheet(this, "Enjambre") {
            addView(menuRow("\u2B07\uFE0F", "Importar agente") { dialog?.dismiss(); showImport() })
            addView(menuRow("\u2139\uFE0F", "Cómo funciona") { dialog?.dismiss(); showAbout() })
            addView(menuRow("\uD83D\uDD11", "Claves y modelos") { dialog?.dismiss(); showKeys() })
            addView(menuRow("\uD83C\uDF10", "Abrir repositorio") { dialog?.dismiss(); openUrl("https://github.com/BJZR/enjambre") })
            addView(spacer(this@MainActivity, 6f))
            addView(text(this@MainActivity, "Enjambre 1.0.0 · hecho para Android", 11.5f, C.dim).apply {
                gravity = Gravity.CENTER
            })
        }
    }

    private fun showAbout() {
        sheet(this, "Cómo funciona") {
            addView(text(this@MainActivity,
                "Enjambre es un gestor de agentes de IA que funciona por completo en tu teléfono.\n\n" +
                    "• Cada agente tiene su propia clave API, modelo, prompt, herramientas y memoria.\n" +
                    "• Crea tantos agentes como quieras y bórralos cuando no los necesites.\n" +
                    "• Las herramientas incluyen archivos, web, portapapeles, notificaciones, apps y shell sin root.\n" +
                    "• Puedes conectar servidores MCP por HTTP (Streamable HTTP) por agente.\n\n" +
                    "No hay cuentas, ni servidor propio, ni conexión a tu PC: tus claves y conversaciones se quedan en el dispositivo.",
                14f, C.muted))
        }
    }

    private fun showKeys() {
        sheet(this, "Claves y modelos") {
            addView(text(this@MainActivity,
                "Cada agente usa la clave del proveedor que elijas. Puedes usar claves distintas en agentes distintos.\n\n" +
                    "• OpenCode: crea una clave en opencode.ai y usa modelos gratis como Grok Code.\n" +
                    "• OpenRouter: tiene modelos :free y una sola clave para cientos de modelos.\n" +
                    "• Google, Groq, DeepSeek, OpenAI, Anthropic, xAI, Mistral y más.\n" +
                    "• También puedes usar cualquier API compatible con OpenAI (Ollama, LM Studio, tu servidor).\n\n" +
                    "La clave se guarda solo en el almacenamiento privado de esta app.",
                14f, C.muted))
            addView(spacer(this@MainActivity, 12f))
            addView(accentButton(this@MainActivity, "Abrir opencode.ai") { openUrl("https://opencode.ai") })
        }
    }

    private fun menuRow(icon: String, label: String, danger: Boolean = false, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(13f), dp(4f), dp(13f))
            isClickable = true
            background = ripple(this@MainActivity, rounded(this@MainActivity, if (danger) C.redSoft else C.surface, 12f))
            setOnClickListener { onClick() }
            addView(text(this@MainActivity, icon, 16f).apply { gravity = Gravity.CENTER })
            addView(text(this@MainActivity, label, 15f, if (danger) C.red else C.text).apply {
                setPadding(dp(12f), 0, 0, 0)
            })
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }
}
