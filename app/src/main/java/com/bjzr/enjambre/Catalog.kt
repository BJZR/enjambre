package com.bjzr.enjambre

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object Catalog {
    data class Model(
        val id: String,
        val name: String,
        val tool: Boolean,
        val reasoning: Boolean,
        val vision: Boolean,
        val ctx: Int,
        val maxOut: Int,
        val costIn: Double,
        val costOut: Double,
        val date: String
    ) {
        val isFree: Boolean get() = costIn == 0.0 && costOut == 0.0
        fun ctxLabel(): String = when {
            ctx >= 1_000_000 -> "${ctx / 1_000_000}M"
            ctx >= 1000 -> "${ctx / 1000}K"
            else -> "$ctx"
        }
    }

    data class Provider(
        val id: String,
        val name: String,
        val api: String,
        val env: List<String>,
        val doc: String,
        val models: List<Model>
    )

    @Volatile
    private var loaded: List<Provider>? = null

    fun providers(ctx: Context): List<Provider> {
        loaded?.let { return it }
        synchronized(this) {
            loaded?.let { return it }
            val list = mutableListOf<Provider>()
            try {
                val raw = ctx.assets.open("catalog.json").bufferedReader().use { it.readText() }
                val o = JSONObject(raw)
                val arr = o.getJSONArray("providers")
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    val models = mutableListOf<Model>()
                    val ma = p.optJSONArray("models") ?: JSONArray()
                    for (j in 0 until ma.length()) {
                        val m = ma.getJSONObject(j)
                        models.add(
                            Model(
                                id = m.getString("id"),
                                name = m.optString("name", m.getString("id")),
                                tool = m.optBoolean("tool", true),
                                reasoning = m.optBoolean("reasoning", false),
                                vision = m.optBoolean("vision", false),
                                ctx = m.optInt("ctx", 0),
                                maxOut = m.optInt("maxOut", 0),
                                costIn = m.optDouble("costIn", 0.0),
                                costOut = m.optDouble("costOut", 0.0),
                                date = m.optString("date")
                            )
                        )
                    }
                    val env = mutableListOf<String>()
                    val ea = p.optJSONArray("env")
                    if (ea != null) for (j in 0 until ea.length()) env.add(ea.getString(j))
                    list.add(
                        Provider(
                            p.getString("id"),
                            p.optString("name", p.getString("id")),
                            p.optString("api"),
                            env,
                            p.optString("doc"),
                            models
                        )
                    )
                }
            } catch (_: Exception) {
            }
            loaded = list
            return list
        }
    }

    fun provider(ctx: Context, id: String): Provider? = providers(ctx).firstOrNull { it.id == id }

    fun model(ctx: Context, provider: String, model: String): Model? =
        provider(ctx, provider)?.models?.firstOrNull { it.id == model }

    fun providerName(ctx: Context, id: String): String =
        provider(ctx, id)?.name ?: if (id == "custom") "Personalizado" else id

    fun modelName(ctx: Context, provider: String, model: String): String =
        model(ctx, provider, model)?.name ?: model

    fun guessBaseUrl(ctx: Context, provider: String): String =
        if (provider == "custom") "" else provider(ctx, provider)?.api ?: ""
}
