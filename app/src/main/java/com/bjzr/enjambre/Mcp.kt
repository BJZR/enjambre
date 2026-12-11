package com.bjzr.enjambre

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

data class McpTool(
    val fullName: String,
    val serverName: String,
    val toolName: String,
    val description: String,
    val inputSchema: JSONObject,
    val client: McpClient
)

data class McpDiscovery(
    val tools: List<McpTool>,
    val errors: List<String>
)

class McpClient(private val server: McpServer) {
    private var sessionId: String? = null
    private var initialized = false
    private var nextId = 1
    private val extraHeaders: JSONObject = try {
        if (server.headers.isBlank()) JSONObject() else JSONObject(server.headers)
    } catch (_: Exception) {
        JSONObject()
    }

    @Synchronized
    fun listTools(): List<McpTool> {
        try {
            ensureInitialized()
            return fetchTools()
        } catch (_: Exception) {
            reset()
            ensureInitialized()
            return fetchTools()
        }
    }

    @Synchronized
    fun call(toolName: String, argsJson: String): String {
        ensureInitialized()
        val args = try {
            if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
        } catch (_: Exception) {
            JSONObject()
        }
        val params = JSONObject().put("name", toolName).put("arguments", args)
        val res = rpc("tools/call", params)
        val content = res.optJSONArray("content")
        val sb = StringBuilder()
        if (content != null) {
            for (i in 0 until content.length()) {
                val part = content.getJSONObject(i)
                when (part.optString("type")) {
                    "text" -> sb.append(part.optString("text")).append('\n')
                    "image" -> sb.append("[imagen ").append(part.optString("mimeType", "?"))
                        .append(", ").append(part.optString("data").length).append(" bytes base64]\n")
                    "resource" -> sb.append(part.optString("resource")).append('\n')
                    else -> sb.append(part.toString()).append('\n')
                }
            }
        } else {
            sb.append(res.toString())
        }
        val text = sb.toString().trim()
        return if (res.optBoolean("isError")) "ERROR: $text" else text.ifBlank { "(sin contenido)" }
    }

    private fun reset() {
        sessionId = null
        initialized = false
    }

    private fun ensureInitialized() {
        if (initialized) return
        val params = JSONObject()
            .put("protocolVersion", "2025-06-18")
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "Enjambre").put("version", "1.0.0"))
        val res = rpc("initialize", params)
        if (res.has("protocolVersion")) {
            // el servidor puede negociar otra versión; seguimos con la suya
        }
        initialized = true
        try {
            notify("notifications/initialized", JSONObject())
        } catch (_: Exception) {
        }
    }

    private fun fetchTools(): List<McpTool> {
        val out = mutableListOf<McpTool>()
        var cursor: String? = null
        var guard = 0
        do {
            val params = JSONObject()
            if (cursor != null) params.put("cursor", cursor)
            val res = rpc("tools/list", params)
            val arr = res.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                val name = t.optString("name")
                if (name.isBlank()) continue
                val schema = t.optJSONObject("inputSchema") ?: JSONObject().put("type", "object")
                out.add(
                    McpTool(
                        fullName = toolKey(server.name.ifBlank { "mcp" }, name),
                        serverName = server.name.ifBlank { "MCP" },
                        toolName = name,
                        description = t.optString("description", "Herramienta MCP $name"),
                        inputSchema = schema,
                        client = this
                    )
                )
            }
            cursor = res.optString("nextCursor").ifBlank { null }
            guard++
        } while (cursor != null && guard < 20)
        return out
    }

    private fun toolKey(server: String, tool: String): String {
        val s = server.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").trim('_').ifBlank { "mcp" }
        val t = tool.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").trim('_').ifBlank { "tool" }
        return ("mcp_" + s.take(18) + "_" + t.take(38)).take(64)
    }

    private fun notify(method: String, params: JSONObject) {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", method)
            .put("params", params)
        post(body.toString(), null)
    }

    private fun rpc(method: String, params: JSONObject?): JSONObject {
        val id = nextId++
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", method)
        if (params != null) body.put("params", params)
        val obj = post(body.toString(), id) ?: throw RuntimeException("MCP sin respuesta")
        val err = obj.optJSONObject("error")
        if (err != null) throw RuntimeException(err.optString("message", "Error MCP"))
        return obj.optJSONObject("result") ?: JSONObject()
    }

    private fun post(body: String, expectId: Int?): JSONObject? {
        val url = URL(server.url.trim())
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.doOutput = true
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json, text/event-stream")
        conn.setRequestProperty("User-Agent", "Enjambre/1.0 (Android MCP)")
        conn.setRequestProperty("MCP-Protocol-Version", "2025-06-18")
        sessionId?.let { conn.setRequestProperty("Mcp-Session-Id", it) }
        extraHeaders.keys().forEach { k ->
            try {
                conn.setRequestProperty(k, extraHeaders.optString(k))
            } catch (_: Exception) {
            }
        }
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        val code = conn.responseCode
        conn.getHeaderField("Mcp-Session-Id")?.let { if (it.isNotBlank()) sessionId = it }
        if (code >= 400) {
            val err = try {
                conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } catch (_: Exception) {
                ""
            }
            conn.disconnect()
            throw RuntimeException("MCP HTTP $code ${err.take(300)}")
        }
        if (expectId == null) {
            try {
                conn.inputStream.close()
            } catch (_: Exception) {
            }
            conn.disconnect()
            return null
        }
        val type = conn.contentType ?: ""
        val result = if (type.contains("event-stream", true) || type.contains("text/plain", true)) {
            parseSse(conn, expectId)
        } else {
            val txt = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            if (txt.isBlank()) null else JSONObject(txt)
        }
        conn.disconnect()
        return result
    }

    private fun parseSse(conn: HttpURLConnection, id: Int): JSONObject? {
        val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
        var line: String?
        val data = StringBuilder()
        while (true) {
            line = reader.readLine() ?: break
            if (line.isEmpty()) {
                if (data.isNotEmpty()) {
                    val obj = try {
                        JSONObject(data.toString())
                    } catch (_: Exception) {
                        null
                    }
                    data.setLength(0)
                    if (obj != null && obj.optInt("id", -1) == id) {
                        try {
                            reader.close()
                        } catch (_: Exception) {
                        }
                        return obj
                    }
                }
                continue
            }
            if (line.startsWith("data:")) {
                if (data.isNotEmpty()) data.append('\n')
                data.append(line.substring(5).trim())
            }
        }
        return null
    }
}

object Mcp {
    private val cache = HashMap<String, McpClient>()

    private fun key(agent: Agent, server: McpServer): String =
        agent.id + "|" + server.name + "|" + server.url + "|" + server.headers.hashCode()

    @Synchronized
    private fun clientFor(agent: Agent, server: McpServer): McpClient =
        cache.getOrPut(key(agent, server)) { McpClient(server) }

    fun discover(agent: Agent): McpDiscovery {
        val tools = mutableListOf<McpTool>()
        val errors = mutableListOf<String>()
        for (server in agent.mcp) {
            if (server.url.isBlank()) continue
            try {
                val list = clientFor(agent, server).listTools()
                val seen = tools.map { it.fullName }.toMutableSet()
                list.forEachIndexed { i, t ->
                    var name = t.fullName
                    if (seen.contains(name)) name = (name.take(56) + "_" + i)
                    tools.add(t.copy(fullName = name))
                    seen.add(name)
                }
            } catch (e: Exception) {
                errors.add("${server.name.ifBlank { server.url }}: ${e.message ?: "error"}")
            }
        }
        return McpDiscovery(tools, errors)
    }

    fun schemaArray(tools: List<McpTool>): JSONArray {
        val arr = JSONArray()
        for (t in tools) {
            arr.put(
                JSONObject()
                    .put("type", "function")
                    .put("function", JSONObject()
                        .put("name", t.fullName)
                        .put("description", "[${t.serverName}] ${t.description}".take(900))
                        .put("parameters", t.inputSchema))
            )
        }
        return arr
    }
}
