package com.bjzr.enjambre

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Store {
    private const val PREFS = "enjambre"
    private const val KEY_AGENTS = "agents"

    private lateinit var app: Context

    fun init(c: Context) {
        app = c.applicationContext
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun agents(): MutableList<Agent> {
        val raw = prefs().getString(KEY_AGENTS, null) ?: return mutableListOf()
        val out = mutableListOf<Agent>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) out.add(Agent.fromJson(arr.getJSONObject(i)))
        } catch (_: Exception) {
        }
        return out
    }

    @Synchronized
    fun saveAgents(list: List<Agent>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs().edit().putString(KEY_AGENTS, arr.toString()).commit()
    }

    @Synchronized
    fun getAgent(id: String): Agent? = agents().firstOrNull { it.id == id }

    @Synchronized
    fun upsert(agent: Agent) {
        val list = agents()
        val i = list.indexOfFirst { it.id == agent.id }
        if (i >= 0) list[i] = agent else list.add(agent)
        saveAgents(list)
    }

    @Synchronized
    fun deleteAgent(id: String) {
        val list = agents()
        list.removeAll { it.id == id }
        saveAgents(list)
        try {
            chatFile(id).delete()
            workspace(id).deleteRecursively()
        } catch (_: Exception) {
        }
    }

    fun chatsDir(): File {
        val d = File(app.filesDir, "chats")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun chatFile(id: String): File = File(chatsDir(), "$id.json")

    fun workspace(id: String): File {
        val d = File(File(app.filesDir, "workspaces"), id)
        if (!d.exists()) d.mkdirs()
        return d
    }

    @Synchronized
    fun loadChat(id: String): MutableList<ChatMsg> {
        val f = chatFile(id)
        if (!f.exists()) return mutableListOf()
        return try {
            val o = JSONObject(f.readText())
            val arr = o.optJSONArray("messages") ?: return mutableListOf()
            val out = mutableListOf<ChatMsg>()
            for (i in 0 until arr.length()) out.add(ChatMsg.fromJson(arr.getJSONObject(i)))
            out
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    @Synchronized
    fun saveChat(id: String, messages: List<ChatMsg>) {
        val keep = if (messages.size > 600) messages.subList(messages.size - 600, messages.size) else messages
        val arr = JSONArray()
        keep.forEach { arr.put(it.toJson()) }
        val o = JSONObject().put("messages", arr)
        val f = chatFile(id)
        val tmp = File(f.parentFile, f.name + ".tmp")
        try {
            tmp.writeText(o.toString())
            if (f.exists()) f.delete()
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun clearChat(id: String) {
        chatFile(id).delete()
    }

    fun importAgent(json: String): Agent? = try {
        val o = JSONObject(json)
        val a = Agent.fromJson(o)
        a.id = java.util.UUID.randomUUID().toString()
        a.createdAt = System.currentTimeMillis()
        a.totalTokens = 0
        a.lastMessage = ""
        upsert(a)
        a
    } catch (_: Exception) {
        null
    }

    fun exportAgent(agent: Agent): String = agent.toJson().toString(2)
}
