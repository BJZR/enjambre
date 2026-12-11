package com.bjzr.enjambre

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AgentRunner(
    private val ctx: Context,
    private val agent: Agent,
    private val history: MutableList<ChatMsg>,
    private val listener: Listener
) {
    interface Listener {
        fun onRoundStart()
        fun onDelta(text: String)
        fun onReasoning(text: String)
        fun onNotice(text: String)
        fun onUsage(total: Long)
        fun onToolStart(call: ToolCall, display: String)
        fun onToolEnd(call: ToolCall, display: String, result: String, ok: Boolean)
        fun onTurnComplete(turn: AssistantTurn)
        fun onFinished()
        fun onError(message: String)
    }

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
        Llm.cancel()
    }

    fun start() {
        val t = Thread {
            try {
                run()
            } catch (e: Exception) {
                listener.onError(e.message ?: e.javaClass.simpleName)
            } finally {
                listener.onFinished()
            }
        }
        t.name = "enjambre-agent"
        t.start()
    }

    private fun run() {
        if (agent.apiKey.isBlank() && agent.provider != "custom") {
            listener.onError("Este agente no tiene clave API. Abre el editor del agente y añade una clave de ${Catalog.providerName(ctx, agent.provider)}.")
            return
        }
        if (agent.model.isBlank()) {
            listener.onError("Este agente no tiene modelo seleccionado.")
            return
        }

        val builtin = Tools.specs(agent)
        var mcpTools = emptyList<McpTool>()
        if (agent.mcp.any { it.url.isNotBlank() }) {
            listener.onNotice("Conectando servidores MCP…")
            val discovery = Mcp.discover(agent)
            mcpTools = discovery.tools
            discovery.errors.forEach { listener.onNotice("MCP: $it") }
        }

        val toolsJson = JSONArray()
        val builtinJson = Tools.schemaArray(builtin)
        for (i in 0 until builtinJson.length()) toolsJson.put(builtinJson.get(i))
        val mcpJson = Mcp.schemaArray(mcpTools)
        for (i in 0 until mcpJson.length()) toolsJson.put(mcpJson.get(i))
        val mcpMap = mcpTools.associateBy { it.fullName }

        var rounds = 0
        while (!cancelled && rounds < 8) {
            rounds++
            listener.onRoundStart()
            val turn = Llm.stream(agent, history, toolsJson, object : StreamListener {
                override fun onDelta(text: String) = listener.onDelta(text)
                override fun onReasoning(text: String) = listener.onReasoning(text)
                override fun onNotice(text: String) = listener.onNotice(text)
                override fun onUsage(total: Long) = listener.onUsage(total)
            }, { cancelled })

            if (cancelled && turn.content.isBlank() && turn.toolCalls.isEmpty()) return

            val assistant = ChatMsg(
                role = "assistant",
                content = turn.content,
                reasoning = turn.reasoning,
                toolCalls = turn.toolCalls.toMutableList()
            )
            synchronized(history) {
                history.add(assistant)
                Store.saveChat(agent.id, history)
            }
            if (turn.usage > 0) {
                agent.totalTokens += turn.usage
                Store.upsert(agent)
            }
            listener.onTurnComplete(turn)

            if (cancelled) return
            if (turn.toolCalls.isEmpty()) {
                agent.lastMessage = turn.content.replace('\n', ' ').take(140)
                Store.upsert(agent)
                return
            }

            for (call in turn.toolCalls) {
                if (cancelled) return
                val display = displayName(call, mcpMap)
                listener.onToolStart(call, display)
                val result = try {
                    if (mcpMap.containsKey(call.name)) {
                        val t = mcpMap[call.name]!!
                        t.client.call(t.toolName, call.args)
                    } else {
                        val args = try {
                            if (call.args.isBlank()) JSONObject() else JSONObject(call.args)
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        Tools.exec(ctx, agent, call.name, args)
                    }
                } catch (e: Exception) {
                    "ERROR: ${e.message}"
                }
                val clipped = if (result.length > 60_000) result.substring(0, 60_000) + "\n… (truncado)" else result
                listener.onToolEnd(call, display, clipped, !clipped.startsWith("ERROR"))
                synchronized(history) {
                    history.add(
                        ChatMsg(
                            role = "tool",
                            content = clipped,
                            toolCallId = call.id,
                            name = call.name
                        )
                    )
                    Store.saveChat(agent.id, history)
                }
            }
        }
        if (rounds >= 8) listener.onNotice("Se alcanzó el límite de 8 rondas de herramientas.")
    }

    private fun displayName(call: ToolCall, mcpMap: Map<String, McpTool>): String {
        val t = mcpMap[call.name]
        return if (t != null) "${t.serverName} · ${t.toolName}" else call.name
    }
}
