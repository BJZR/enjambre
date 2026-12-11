package com.bjzr.enjambre

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ToolCall(
    var id: String,
    var name: String,
    var args: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("args", args)

    companion object {
        fun fromJson(o: JSONObject): ToolCall = ToolCall(
            o.optString("id"),
            o.optString("name"),
            o.optString("args", "{}")
        )
    }
}

data class McpServer(
    var name: String = "",
    var url: String = "",
    var headers: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("url", url)
        .put("headers", headers)

    companion object {
        fun fromJson(o: JSONObject): McpServer = McpServer(
            o.optString("name"),
            o.optString("url"),
            o.optString("headers")
        )
    }
}

data class ChatMsg(
    var role: String,
    var content: String = "",
    var reasoning: String = "",
    var toolCalls: MutableList<ToolCall> = mutableListOf(),
    var toolCallId: String = "",
    var name: String = "",
    var ts: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
            .put("role", role)
            .put("content", content)
            .put("reasoning", reasoning)
            .put("toolCallId", toolCallId)
            .put("name", name)
            .put("ts", ts)
        val arr = JSONArray()
        toolCalls.forEach { arr.put(it.toJson()) }
        o.put("toolCalls", arr)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): ChatMsg {
            val calls = mutableListOf<ToolCall>()
            val arr = o.optJSONArray("toolCalls")
            if (arr != null) for (i in 0 until arr.length()) calls.add(ToolCall.fromJson(arr.getJSONObject(i)))
            return ChatMsg(
                role = o.optString("role", "user"),
                content = o.optString("content"),
                reasoning = o.optString("reasoning"),
                toolCalls = calls,
                toolCallId = o.optString("toolCallId"),
                name = o.optString("name"),
                ts = o.optLong("ts", System.currentTimeMillis())
            )
        }
    }
}

data class Agent(
    var id: String = UUID.randomUUID().toString(),
    var name: String = "Agente",
    var emoji: String = "\uD83E\uDD16",
    var color: Int = 0,
    var provider: String = "opencode",
    var model: String = "grok-code",
    var apiKey: String = "",
    var baseUrl: String = "https://opencode.ai/inference/openai/v1",
    var systemPrompt: String = "",
    var temperature: Double = 0.7,
    var maxTokens: Int = 4096,
    var tools: MutableSet<String> = defaultTools(),
    var mcp: MutableList<McpServer> = mutableListOf(),
    var createdAt: Long = System.currentTimeMillis(),
    var totalTokens: Long = 0,
    var lastMessage: String = ""
) {
    fun workspaceName(): String = id

    fun toJson(): JSONObject {
        val o = JSONObject()
            .put("id", id)
            .put("name", name)
            .put("emoji", emoji)
            .put("color", color)
            .put("provider", provider)
            .put("model", model)
            .put("apiKey", apiKey)
            .put("baseUrl", baseUrl)
            .put("systemPrompt", systemPrompt)
            .put("temperature", temperature)
            .put("maxTokens", maxTokens)
            .put("createdAt", createdAt)
            .put("totalTokens", totalTokens)
            .put("lastMessage", lastMessage)
        val t = JSONArray()
        tools.forEach { t.put(it) }
        o.put("tools", t)
        val m = JSONArray()
        mcp.forEach { m.put(it.toJson()) }
        o.put("mcp", m)
        return o
    }

    fun copyAsNew(nameSuffix: String = " (copia)"): Agent {
        val c = fromJson(toJson())
        c.id = UUID.randomUUID().toString()
        c.name = name + nameSuffix
        c.createdAt = System.currentTimeMillis()
        c.totalTokens = 0
        c.lastMessage = ""
        return c
    }

    companion object {
        fun defaultTools(): MutableSet<String> = mutableSetOf(
            "fs_list", "fs_read", "fs_write", "http_fetch", "web_search",
            "time_now", "device_info", "open_url", "share_text",
            "clipboard_get", "clipboard_set", "notify"
        )

        fun fromJson(o: JSONObject): Agent {
            val tools = mutableSetOf<String>()
            val t = o.optJSONArray("tools")
            if (t != null) for (i in 0 until t.length()) tools.add(t.getString(i))
            else tools.addAll(defaultTools())
            val mcp = mutableListOf<McpServer>()
            val m = o.optJSONArray("mcp")
            if (m != null) for (i in 0 until m.length()) mcp.add(McpServer.fromJson(m.getJSONObject(i)))
            return Agent(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Agente"),
                emoji = o.optString("emoji", "\uD83E\uDD16"),
                color = o.optInt("color", 0),
                provider = o.optString("provider", "opencode"),
                model = o.optString("model", "grok-code"),
                apiKey = o.optString("apiKey"),
                baseUrl = o.optString("baseUrl", "https://opencode.ai/inference/openai/v1"),
                systemPrompt = o.optString("systemPrompt"),
                temperature = o.optDouble("temperature", 0.7),
                maxTokens = o.optInt("maxTokens", 4096),
                tools = tools,
                mcp = mcp,
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                totalTokens = o.optLong("totalTokens", 0),
                lastMessage = o.optString("lastMessage")
            )
        }
    }
}
