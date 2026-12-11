package com.bjzr.enjambre

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.LinkedHashMap

data class AssistantTurn(
    var content: String = "",
    var reasoning: String = "",
    val toolCalls: MutableList<ToolCall> = mutableListOf(),
    var usage: Long = 0
)

interface StreamListener {
    fun onDelta(text: String) {}
    fun onReasoning(text: String) {}
    fun onNotice(text: String) {}
    fun onUsage(total: Long) {}
}

object Llm {
    @Volatile
    private var active: HttpURLConnection? = null

    fun cancel() {
        try {
            active?.disconnect()
        } catch (_: Exception) {
        }
        active = null
    }

    fun endpoint(agent: Agent): String {
        var b = agent.baseUrl.trim()
        if (b.isEmpty()) b = Catalog.guessBaseUrl(App.ctx, agent.provider)
        if (b.isEmpty()) b = "https://opencode.ai/inference/openai/v1"
        while (b.endsWith("/")) b = b.dropLast(1)
        return if (b.contains("/chat/completions")) b else "$b/chat/completions"
    }

    fun stream(
        agent: Agent,
        history: List<ChatMsg>,
        tools: JSONArray,
        listener: StreamListener,
        isCancelled: () -> Boolean
    ): AssistantTurn {
        if (agent.provider == "anthropic") {
            return streamAnthropic(agent, history, tools, listener, isCancelled)
        }
        val base = JSONObject()
            .put("model", agent.model)
            .put("messages", wireMessages(agent, history))
            .put("stream", true)
        if (agent.temperature >= 0) base.put("temperature", agent.temperature)
        if (agent.maxTokens > 0) base.put("max_tokens", agent.maxTokens)
        if (tools.length() > 0) {
            base.put("tools", tools)
            base.put("tool_choice", "auto")
        }

        var conn = post(agent, base.toString())
        if (conn.responseCode >= 400) {
            val code = conn.responseCode
            val err = readError(conn)
            conn.disconnect()
            if (!isParamError(code)) throw RuntimeException(cleanError(err))
            val slim = JSONObject(base.toString())
            slim.remove("temperature")
            slim.remove("max_tokens")
            conn = post(agent, slim.toString())
            if (conn.responseCode >= 400) {
                val code2 = conn.responseCode
                val err2 = readError(conn)
                conn.disconnect()
                if (!isParamError(code2)) throw RuntimeException(cleanError(err2, err))
                if (slim.has("tools")) {
                    slim.remove("tools")
                    slim.remove("tool_choice")
                    conn = post(agent, slim.toString())
                    if (conn.responseCode >= 400) {
                        val err3 = readError(conn)
                        conn.disconnect()
                        throw RuntimeException(cleanError(err3, err2, err))
                    }
                    listener.onNotice("Este modelo no acepta herramientas; respondiendo sin ellas.")
                } else {
                    throw RuntimeException(cleanError(err2, err))
                }
            } else {
                listener.onNotice("El modelo rechazó temperatura/tokens; usando valores por defecto.")
            }
        }

        val turn = AssistantTurn()
        val contentType = conn.contentType ?: ""
        active = conn
        try {
            if (contentType.contains("event-stream", true)) {
                readSse(conn, turn, listener, isCancelled)
            } else {
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                readWhole(body, turn, listener)
            }
        } finally {
            if (active === conn) active = null
            conn.disconnect()
        }
        return turn
    }

    private fun isParamError(code: Int): Boolean = code == 400 || code == 422

    private fun anthropicEndpoint(agent: Agent): String {
        var b = agent.baseUrl.trim()
        if (b.isEmpty()) b = "https://api.anthropic.com/v1"
        while (b.endsWith("/")) b = b.dropLast(1)
        return if (b.endsWith("/messages")) b else "$b/messages"
    }

    private fun systemText(agent: Agent): String {
        val sys = StringBuilder()
        if (agent.systemPrompt.isNotBlank()) sys.append(agent.systemPrompt.trim()).append("\n\n")
        sys.append("[Entorno] App Enjambre en Android. ")
        sys.append("Workspace privado del agente: ").append(Store.workspace(agent.id).absolutePath).append(". ")
        sys.append("Fecha: ").append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())).append(". ")
        sys.append("Usa rutas relativas dentro del workspace. No inventes resultados de herramientas.")
        return sys.toString()
    }

    private fun textBlock(value: String): JSONObject =
        JSONObject().put("type", "text").put("text", value.ifBlank { "(mensaje vacío)" })

    private fun putBlocks(out: JSONArray, role: String, blocks: JSONArray) {
        if (blocks.length() == 0) return
        val last = if (out.length() > 0) out.optJSONObject(out.length() - 1) else null
        if (last != null && last.optString("role") == role) {
            val content = last.optJSONArray("content") ?: JSONArray()
            for (i in 0 until blocks.length()) content.put(blocks.get(i))
            last.put("content", content)
        } else {
            out.put(JSONObject().put("role", role).put("content", blocks))
        }
    }

    private fun anthropicMessages(history: List<ChatMsg>): JSONArray {
        val out = JSONArray()
        var toolResults = JSONArray()

        fun flushToolResults() {
            if (toolResults.length() == 0) return
            val blocks = toolResults
            toolResults = JSONArray()
            putBlocks(out, "user", blocks)
        }

        for (m in trim(history)) {
            when (m.role) {
                "tool" -> {
                    toolResults.put(
                        JSONObject()
                            .put("type", "tool_result")
                            .put("tool_use_id", m.toolCallId)
                            .put("content", m.content.ifBlank { "(sin contenido)" })
                    )
                }
                "assistant" -> {
                    flushToolResults()
                    val blocks = JSONArray()
                    if (m.content.isNotBlank()) blocks.put(textBlock(m.content))
                    for (c in m.toolCalls) {
                        if (c.name.isBlank()) continue
                        val input = try {
                            if (c.args.isBlank()) JSONObject() else JSONObject(c.args)
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        blocks.put(
                            JSONObject()
                                .put("type", "tool_use")
                                .put("id", c.id)
                                .put("name", c.name)
                                .put("input", input)
                        )
                    }
                    putBlocks(out, "assistant", blocks)
                }
                else -> {
                    flushToolResults()
                    putBlocks(out, "user", JSONArray().put(textBlock(m.content)))
                }
            }
        }
        flushToolResults()

        if (out.length() > 0 && out.getJSONObject(0).optString("role") == "assistant") {
            val shifted = JSONArray()
            shifted.put(JSONObject().put("role", "user").put("content", JSONArray().put(textBlock("(continúa)"))))
            for (i in 0 until out.length()) shifted.put(out.get(i))
            return shifted
        }
        return out
    }

    private fun anthropicTools(tools: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until tools.length()) {
            val t = tools.optJSONObject(i) ?: continue
            val fn = t.optJSONObject("function") ?: continue
            val name = fn.optString("name")
            if (name.isBlank()) continue
            out.put(
                JSONObject()
                    .put("name", name.take(64))
                    .put("description", fn.optString("description").take(900))
                    .put("input_schema", fn.optJSONObject("parameters") ?: JSONObject().put("type", "object"))
            )
        }
        return out
    }

    private fun postAnthropic(agent: Agent, body: String): HttpURLConnection {
        val conn = URL(anthropicEndpoint(agent)).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 30_000
        conn.readTimeout = 180_000
        conn.doOutput = true
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "text/event-stream, application/json")
        conn.setRequestProperty("anthropic-version", "2023-06-01")
        conn.setRequestProperty("User-Agent", "Enjambre/1.0 (Android)")
        val key = agent.apiKey.trim()
        if (key.isNotEmpty()) conn.setRequestProperty("x-api-key", key)
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        return conn
    }

    private fun streamAnthropic(
        agent: Agent,
        history: List<ChatMsg>,
        tools: JSONArray,
        listener: StreamListener,
        isCancelled: () -> Boolean
    ): AssistantTurn {
        val maxOut = if (agent.maxTokens > 0) agent.maxTokens.coerceIn(256, 64_000) else 8192
        val base = JSONObject()
            .put("model", agent.model)
            .put("system", systemText(agent))
            .put("messages", anthropicMessages(history))
            .put("max_tokens", maxOut)
            .put("stream", true)
        if (agent.temperature >= 0) base.put("temperature", agent.temperature.coerceIn(0.0, 1.0))
        val atools = anthropicTools(tools)
        if (atools.length() > 0) {
            base.put("tools", atools)
            base.put("tool_choice", JSONObject().put("type", "auto"))
        }

        var conn = postAnthropic(agent, base.toString())
        if (conn.responseCode >= 400) {
            val code = conn.responseCode
            val err = readError(conn)
            conn.disconnect()
            if (!isParamError(code)) throw RuntimeException(cleanError(err))
            val slim = JSONObject(base.toString())
            slim.remove("temperature")
            conn = postAnthropic(agent, slim.toString())
            if (conn.responseCode >= 400) {
                val code2 = conn.responseCode
                val err2 = readError(conn)
                conn.disconnect()
                if (!isParamError(code2)) throw RuntimeException(cleanError(err2, err))
                if (slim.has("tools")) {
                    slim.remove("tools")
                    slim.remove("tool_choice")
                    conn = postAnthropic(agent, slim.toString())
                    if (conn.responseCode >= 400) {
                        val err3 = readError(conn)
                        conn.disconnect()
                        throw RuntimeException(cleanError(err3, err2, err))
                    }
                    listener.onNotice("Este modelo no acepta herramientas; respondiendo sin ellas.")
                } else {
                    throw RuntimeException(cleanError(err2, err))
                }
            } else {
                listener.onNotice("El modelo rechazó temperatura; usando el valor por defecto.")
            }
        }

        val turn = AssistantTurn()
        val ctype = conn.contentType ?: ""
        active = conn
        try {
            if (ctype.contains("event-stream", true)) {
                readAnthropicSse(conn, turn, listener, isCancelled)
            } else {
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                readAnthropicWhole(body, turn, listener)
            }
        } finally {
            if (active === conn) active = null
            conn.disconnect()
        }
        return turn
    }

    private fun readAnthropicSse(
        conn: HttpURLConnection,
        turn: AssistantTurn,
        listener: StreamListener,
        isCancelled: () -> Boolean
    ) {
        val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
        val calls = LinkedHashMap<Int, ToolCall>()
        var inputTokens = 0L
        var outputTokens = 0L
        var done = false
        try {
            while (!done) {
                if (isCancelled()) break
                val line = reader.readLine() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.substring(5).trim()
                if (data.isEmpty()) continue
                val obj = try {
                    JSONObject(data)
                } catch (_: Exception) {
                    continue
                }
                when (obj.optString("type")) {
                    "message_start" -> {
                        val usage = obj.optJSONObject("message")?.optJSONObject("usage")
                        if (usage != null) inputTokens = usage.optLong("input_tokens", 0)
                    }
                    "content_block_start" -> {
                        val idx = obj.optInt("index")
                        val block = obj.optJSONObject("content_block")
                        if (block != null && block.optString("type") == "tool_use") {
                            calls[idx] = ToolCall(block.optString("id"), block.optString("name"), "")
                        }
                    }
                    "content_block_delta" -> {
                        val idx = obj.optInt("index")
                        val delta = obj.optJSONObject("delta") ?: continue
                        when (delta.optString("type")) {
                            "text_delta" -> {
                                val t = delta.optString("text")
                                if (t.isNotEmpty()) {
                                    turn.content += t
                                    listener.onDelta(t)
                                }
                            }
                            "thinking_delta" -> {
                                val t = delta.optString("thinking")
                                if (t.isNotEmpty()) {
                                    turn.reasoning += t
                                    listener.onReasoning(t)
                                }
                            }
                            "input_json_delta" -> {
                                val c = calls.getOrPut(idx) { ToolCall("", "", "") }
                                c.args += delta.optString("partial_json")
                            }
                        }
                    }
                    "message_delta" -> {
                        val usage = obj.optJSONObject("usage")
                        if (usage != null) outputTokens = usage.optLong("output_tokens", 0)
                    }
                    "error" -> {
                        val msg = obj.optJSONObject("error")?.optString("message") ?: "Error del proveedor"
                        throw RuntimeException(msg)
                    }
                    "message_stop" -> done = true
                }
            }
        } finally {
            try {
                reader.close()
            } catch (_: Exception) {
            }
        }
        for ((_, c) in calls) {
            if (c.name.isBlank()) continue
            if (c.id.isBlank()) c.id = "call_" + Math.abs(c.name.hashCode()) + "_" + System.nanoTime()
            turn.toolCalls.add(c)
        }
        val total = inputTokens + outputTokens
        if (total > 0) {
            turn.usage = total
            listener.onUsage(total)
        }
    }

    private fun readAnthropicWhole(body: String, turn: AssistantTurn, listener: StreamListener) {
        val obj = JSONObject(body)
        if (obj.has("error")) {
            val e = obj.optJSONObject("error")
            throw RuntimeException(e?.optString("message") ?: obj.toString().take(500))
        }
        val content = obj.optJSONArray("content") ?: throw RuntimeException("Respuesta inesperada del proveedor")
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (block.optString("type")) {
                "text" -> {
                    val t = block.optString("text")
                    if (t.isNotEmpty()) {
                        turn.content += t
                        listener.onDelta(t)
                    }
                }
                "thinking" -> {
                    val t = block.optString("thinking")
                    if (t.isNotEmpty()) {
                        turn.reasoning += t
                        listener.onReasoning(t)
                    }
                }
                "tool_use" -> {
                    val input = block.optJSONObject("input") ?: JSONObject()
                    turn.toolCalls.add(
                        ToolCall(
                            id = block.optString("id", "call_$i"),
                            name = block.optString("name"),
                            args = input.toString()
                        )
                    )
                }
            }
        }
        val usage = obj.optJSONObject("usage")
        if (usage != null) {
            val total = usage.optLong("input_tokens", 0) + usage.optLong("output_tokens", 0)
            if (total > 0) {
                turn.usage = total
                listener.onUsage(total)
            }
        }
    }

    private fun post(agent: Agent, body: String): HttpURLConnection {
        val url = URL(endpoint(agent))
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 30_000
        conn.readTimeout = 180_000
        conn.doOutput = true
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "text/event-stream, application/json")
        conn.setRequestProperty("User-Agent", "Enjambre/1.0 (Android)")
        if (agent.provider == "openrouter") {
            conn.setRequestProperty("HTTP-Referer", "https://github.com/BJZR/enjambre")
            conn.setRequestProperty("X-Title", "Enjambre")
        }
        val key = agent.apiKey.trim()
        if (key.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $key")
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        return conn
    }

    private fun readError(conn: HttpURLConnection): String {
        val body = try {
            val s = if (conn.errorStream != null) conn.errorStream else conn.inputStream
            s.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            ""
        }
        return "HTTP ${conn.responseCode}\n${body.take(1200)}"
    }

    private fun cleanError(vararg errors: String): String {
        for (e in errors) {
            try {
                val i = e.indexOf("{")
                if (i >= 0) {
                    val o = JSONObject(e.substring(i))
                    val err = o.optJSONObject("error")
                    if (err != null) {
                        val msg = err.optString("message")
                        if (msg.isNotEmpty()) return msg
                    }
                    val msg = o.optString("message")
                    if (msg.isNotEmpty()) return msg
                }
            } catch (_: Exception) {
            }
        }
        return errors.firstOrNull { it.isNotBlank() }?.take(600) ?: "Error de red"
    }

    private fun readSse(
        conn: HttpURLConnection,
        turn: AssistantTurn,
        listener: StreamListener,
        isCancelled: () -> Boolean
    ) {
        val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
        val calls = LinkedHashMap<Int, ToolCall>()
        var line: String?
        while (true) {
            if (isCancelled()) break
            line = reader.readLine() ?: break
            if (!line.startsWith("data:")) continue
            val data = line.substring(5).trim()
            if (data.isEmpty() || data == "[DONE]") continue
            try {
                val obj = JSONObject(data)
                val usage = obj.optJSONObject("usage")
                if (usage != null) {
                    val total = usage.optLong("total_tokens", 0)
                    if (total > 0) {
                        turn.usage = total
                        listener.onUsage(total)
                    }
                }
                val choices = obj.optJSONArray("choices") ?: continue
                if (choices.length() == 0) continue
                val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                appendContent(delta, turn, listener)
                val tcs = delta.optJSONArray("tool_calls")
                if (tcs != null) {
                    for (i in 0 until tcs.length()) {
                        val tc = tcs.getJSONObject(i)
                        val idx = tc.optInt("index", i)
                        val cur = calls.getOrPut(idx) { ToolCall("", "", "") }
                        val id = tc.optString("id")
                        if (id.isNotEmpty()) cur.id = id
                        val fn = tc.optJSONObject("function")
                        if (fn != null) {
                            val n = fn.optString("name")
                            if (n.isNotEmpty()) cur.name = n
                            cur.args += fn.optString("arguments")
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        for ((_, c) in calls) {
            if (c.id.isEmpty()) c.id = "call_" + Math.abs(c.name.hashCode()) + "_" + System.nanoTime()
            turn.toolCalls.add(c)
        }
        try {
            reader.close()
        } catch (_: Exception) {
        }
    }

    private fun appendContent(delta: JSONObject, turn: AssistantTurn, listener: StreamListener) {
        val c = delta.opt("content")
        if (c is String && c.isNotEmpty()) {
            turn.content += c
            listener.onDelta(c)
        }
        val r = delta.opt("reasoning_content") ?: delta.opt("reasoning")
        if (r is String && r.isNotEmpty()) {
            turn.reasoning += r
            listener.onReasoning(r)
        }
    }

    private fun readWhole(body: String, turn: AssistantTurn, listener: StreamListener) {
        val obj = JSONObject(body)
        if (obj.has("error")) {
            val e = obj.optJSONObject("error")
            throw RuntimeException(e?.optString("message") ?: obj.toString().take(500))
        }
        val choices = obj.optJSONArray("choices") ?: throw RuntimeException("Respuesta inesperada del proveedor")
        if (choices.length() == 0) throw RuntimeException("El proveedor devolvió una respuesta vacía")
        val msg = choices.getJSONObject(0).optJSONObject("message") ?: throw RuntimeException("Sin mensaje")
        val c = msg.opt("content")
        if (c is String) {
            turn.content = c
            listener.onDelta(c)
        }
        val r = msg.opt("reasoning_content") ?: msg.opt("reasoning")
        if (r is String) {
            turn.reasoning = r
            listener.onReasoning(r)
        }
        val tcs = msg.optJSONArray("tool_calls")
        if (tcs != null) for (i in 0 until tcs.length()) {
            val tc = tcs.getJSONObject(i)
            val fn = tc.optJSONObject("function") ?: continue
            turn.toolCalls.add(
                ToolCall(
                    id = tc.optString("id", "call_$i"),
                    name = fn.optString("name"),
                    args = fn.optString("arguments", "{}")
                )
            )
        }
        val usage = obj.optJSONObject("usage")
        if (usage != null) {
            val total = usage.optLong("total_tokens", 0)
            if (total > 0) {
                turn.usage = total
                listener.onUsage(total)
            }
        }
    }

    private fun wireMessages(agent: Agent, history: List<ChatMsg>): JSONArray {
        val arr = JSONArray()
        val sys = StringBuilder()
        if (agent.systemPrompt.isNotBlank()) sys.append(agent.systemPrompt.trim()).append("\n\n")
        sys.append("[Entorno] App Enjambre en Android. ")
        sys.append("Workspace privado del agente: ").append(Store.workspace(agent.id).absolutePath).append(". ")
        sys.append("Fecha: ").append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())).append(". ")
        sys.append("Usa rutas relativas dentro del workspace. No inventes resultados de herramientas.")
        arr.put(JSONObject().put("role", "system").put("content", sys.toString()))

        for (m in trim(history)) {
            val o = JSONObject().put("role", m.role)
            when (m.role) {
                "tool" -> {
                    o.put("content", m.content)
                    o.put("tool_call_id", m.toolCallId)
                }
                "assistant" -> {
                    o.put("content", m.content)
                    if (m.toolCalls.isNotEmpty()) {
                        val tc = JSONArray()
                        for (c in m.toolCalls) {
                            tc.put(
                                JSONObject()
                                    .put("id", c.id)
                                    .put("type", "function")
                                    .put("function", JSONObject().put("name", c.name).put("arguments", c.args.ifBlank { "{}" }))
                            )
                        }
                        o.put("tool_calls", tc)
                    }
                }
                else -> o.put("content", m.content)
            }
            arr.put(o)
        }
        return arr
    }

    private fun trim(history: List<ChatMsg>): List<ChatMsg> {
        var list = history
        if (list.size > 60) list = list.subList(list.size - 60, list.size)
        var total = 0
        for (m in list) total += m.content.length + m.reasoning.length
        var start = 0
        while (total > 120_000 && start < list.size - 8) {
            total -= list[start].content.length + list[start].reasoning.length
            start++
        }
        var out = list.subList(start, list.size)
        while (out.isNotEmpty() && out.first().role == "tool") out = out.drop(1)
        return out
    }
}
