package com.bjzr.enjambre

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class ToolSpec(
    val name: String,
    val description: String,
    val params: JSONObject,
    val required: List<String>
)

object Tools {
    private const val MAX_READ = 120_000
    private const val MAX_HTTP = 250_000

    fun specs(agent: Agent): List<ToolSpec> = all.filter { agent.tools.contains(it.name) }

    private fun p(type: String, desc: String) =
        JSONObject().put("type", type).put("description", desc)

    private fun spec(name: String, desc: String, props: JSONObject, required: List<String> = emptyList()) =
        ToolSpec(name, desc, JSONObject().put("type", "object").put("properties", props), required)

    val all: List<ToolSpec> = listOf(
        spec(
            "fs_list",
            "Lista archivos y carpetas del workspace del agente. Devuelve nombre, tipo y tamaño.",
            JSONObject().put("path", p("string", "Ruta relativa dentro del workspace. Vacío = raíz."))
        ),
        spec(
            "fs_read",
            "Lee un archivo de texto del workspace.",
            JSONObject().put("path", p("string", "Ruta relativa del archivo.")),
            listOf("path")
        ),
        spec(
            "fs_write",
            "Crea o sobrescribe un archivo de texto en el workspace.",
            JSONObject()
                .put("path", p("string", "Ruta relativa del archivo."))
                .put("content", p("string", "Contenido completo a escribir.")),
            listOf("path", "content")
        ),
        spec(
            "fs_delete",
            "Borra un archivo o carpeta del workspace.",
            JSONObject().put("path", p("string", "Ruta relativa a borrar.")),
            listOf("path")
        ),
        spec(
            "http_fetch",
            "Hace una petición HTTP(S) y devuelve el cuerpo (texto, hasta 250 KB). Útil para APIs y páginas.",
            JSONObject()
                .put("url", p("string", "URL completa http(s)."))
                .put("method", p("string", "GET, POST, PUT, DELETE. Por defecto GET."))
                .put("headers", p("string", "Objeto JSON con cabeceras opcionales."))
                .put("body", p("string", "Cuerpo de la petición, opcional.")),
            listOf("url")
        ),
        spec(
            "web_search",
            "Busca en la web y devuelve título, URL y resumen de los mejores resultados.",
            JSONObject().put("query", p("string", "Consulta de búsqueda.")),
            listOf("query")
        ),
        spec(
            "time_now",
            "Fecha y hora actuales del dispositivo.",
            JSONObject()
        ),
        spec(
            "device_info",
            "Información del dispositivo: modelo, Android, pantalla y batería.",
            JSONObject()
        ),
        spec(
            "list_apps",
            "Lista las aplicaciones instaladas en el teléfono (paquete y nombre).",
            JSONObject()
        ),
        spec(
            "open_url",
            "Abre una URL en el navegador del teléfono.",
            JSONObject().put("url", p("string", "URL http(s) o esquema de app.")),
            listOf("url")
        ),
        spec(
            "share_text",
            "Comparte texto con otras apps mediante el menú de Android.",
            JSONObject().put("text", p("string", "Texto a compartir.")),
            listOf("text")
        ),
        spec(
            "clipboard_get",
            "Lee el texto actual del portapapeles.",
            JSONObject()
        ),
        spec(
            "clipboard_set",
            "Copia texto al portapapeles.",
            JSONObject().put("text", p("string", "Texto a copiar.")),
            listOf("text")
        ),
        spec(
            "notify",
            "Muestra una notificación en Android.",
            JSONObject()
                .put("title", p("string", "Título."))
                .put("body", p("string", "Cuerpo del mensaje.")),
            listOf("title", "body")
        ),
        spec(
            "shell",
            "Ejecuta un comando de shell de Android (sin root) dentro del workspace. Úsalo con cuidado.",
            JSONObject()
                .put("command", p("string", "Comando a ejecutar."))
                .put("timeout", p("integer", "Segundos de espera, máximo 120.")),
            listOf("command")
        )
    )

    fun schemaArray(specs: List<ToolSpec>): JSONArray {
        val arr = JSONArray()
        for (s in specs) {
            val params = JSONObject(s.params.toString())
            if (s.required.isNotEmpty()) {
                val req = JSONArray()
                s.required.forEach { req.put(it) }
                params.put("required", req)
            }
            arr.put(
                JSONObject()
                    .put("type", "function")
                    .put("function", JSONObject()
                        .put("name", s.name)
                        .put("description", s.description)
                        .put("parameters", params))
            )
        }
        return arr
    }

    fun exec(ctx: Context, agent: Agent, name: String, args: JSONObject): String {
        return try {
            when (name) {
                "fs_list" -> fsList(agent, args.optString("path"))
                "fs_read" -> fsRead(agent, args.optString("path"))
                "fs_write" -> fsWrite(agent, args.optString("path"), args.optString("content"))
                "fs_delete" -> fsDelete(agent, args.optString("path"))
                "http_fetch" -> httpFetch(args)
                "web_search" -> webSearch(args.optString("query"))
                "time_now" -> timeNow()
                "device_info" -> deviceInfo(ctx)
                "list_apps" -> listApps(ctx)
                "open_url" -> openUrl(ctx, args.optString("url"))
                "share_text" -> shareText(ctx, args.optString("text"))
                "clipboard_get" -> clipboardGet(ctx)
                "clipboard_set" -> clipboardSet(ctx, args.optString("text"))
                "notify" -> notify(ctx, args.optString("title"), args.optString("body"))
                "shell" -> shell(agent, args.optString("command"), args.optInt("timeout", 30))
                else -> "ERROR: herramienta desconocida: $name"
            }
        } catch (e: Exception) {
            "ERROR: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun resolve(agent: Agent, path: String): File {
        val ws = Store.workspace(agent.id).canonicalFile
        var rel = path.trim().replace('\\', '/').trimStart('/')
        if (rel.isEmpty() || rel == ".") rel = "."
        val f = File(ws, rel).canonicalFile
        if (f != ws && !f.path.startsWith(ws.path + File.separator)) {
            throw IllegalArgumentException("La ruta sale del workspace")
        }
        return f
    }

    private fun fsList(agent: Agent, path: String): String {
        val f = resolve(agent, path)
        if (!f.exists()) return "ERROR: no existe ${f.name}"
        if (!f.isDirectory) return "ERROR: no es una carpeta"
        val items = f.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        if (items.isEmpty()) return "(carpeta vacía)"
        val sb = StringBuilder()
        for (it in items.take(300)) {
            if (it.isDirectory) sb.append("[DIR]  ").append(it.name).append("/\n")
            else sb.append(String.format("%-7s", humanSize(it.length()))).append(it.name).append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun fsRead(agent: Agent, path: String): String {
        val f = resolve(agent, path)
        if (!f.exists() || !f.isFile) return "ERROR: archivo no encontrado"
        if (f.length() > 2_000_000) return "ERROR: archivo demasiado grande (${humanSize(f.length())})"
        val txt = f.readText()
        return if (txt.length > MAX_READ) txt.substring(0, MAX_READ) + "\n… (truncado)" else txt
    }

    private fun fsWrite(agent: Agent, path: String, content: String): String {
        if (path.isBlank()) return "ERROR: falta la ruta"
        if (content.length > 2_000_000) return "ERROR: contenido demasiado grande"
        val f = resolve(agent, path)
        if (f == Store.workspace(agent.id)) return "ERROR: ruta inválida"
        f.parentFile?.mkdirs()
        f.writeText(content)
        return "OK: escrito ${path} (${humanSize(f.length())})"
    }

    private fun fsDelete(agent: Agent, path: String): String {
        val f = resolve(agent, path)
        if (f == Store.workspace(agent.id)) return "ERROR: no puedes borrar la raíz del workspace"
        if (!f.exists()) return "ERROR: no existe"
        val ok = if (f.isDirectory) f.deleteRecursively() else f.delete()
        return if (ok) "OK: borrado ${path}" else "ERROR: no se pudo borrar"
    }

    private fun httpFetch(args: JSONObject): String {
        val urlStr = args.optString("url")
        if (urlStr.isBlank()) return "ERROR: falta url"
        val method = args.optString("method", "GET").uppercase(Locale.US)
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 20_000
        conn.readTimeout = 45_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Enjambre/1.0")
        val headers = args.optString("headers")
        if (headers.isNotBlank()) {
            try {
                val h = JSONObject(headers)
                h.keys().forEach { k -> conn.setRequestProperty(k, h.optString(k)) }
            } catch (_: Exception) {
            }
        }
        val body = args.optString("body")
        if (method != "GET" && method != "HEAD") {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val text = stream?.bufferedReader()?.use { r ->
            val sb = StringBuilder()
            val buf = CharArray(8192)
            while (sb.length < MAX_HTTP) {
                val n = r.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
            }
            sb.toString()
        } ?: ""
        conn.disconnect()
        return "HTTP $code\n${text.take(MAX_HTTP)}"
    }

    private fun webSearch(query: String): String {
        if (query.isBlank()) return "ERROR: falta la consulta"
        try {
            val q = URLEncoder.encode(query, "UTF-8")
            val html = getText("https://html.duckduckgo.com/html/?q=$q", 80_000)
            val titleRe = Regex("""<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
            val snipRe = Regex("""class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
            val titles = titleRe.findAll(html).toList()
            val snips = snipRe.findAll(html).map { clean(it.groupValues[1]) }.toList()
            if (titles.isNotEmpty()) {
                val sb = StringBuilder()
                titles.take(6).forEachIndexed { i, m ->
                    var link = m.groupValues[1]
                    val u = link.indexOf("uddg=")
                    if (u >= 0) {
                        link = URLDecoder.decode(link.substring(u + 5).substringBefore('&'), "UTF-8")
                    }
                    sb.append(i + 1).append(". ").append(clean(m.groupValues[2])).append('\n')
                    sb.append("   ").append(link).append('\n')
                    if (i < snips.size) sb.append("   ").append(snips[i].take(300)).append('\n')
                    sb.append('\n')
                }
                return sb.toString().trim()
            }
        } catch (_: Exception) {
        }
        try {
            val q = URLEncoder.encode(query, "UTF-8")
            val json = JSONObject(getText("https://api.duckduckgo.com/?q=$q&format=json&no_html=1&skip_disambig=1", 60_000))
            val sb = StringBuilder()
            val abs = json.optString("AbstractText")
            if (abs.isNotBlank()) sb.append(abs).append("\n\n")
            val topics = json.optJSONArray("RelatedTopics")
            if (topics != null) for (i in 0 until topics.length()) {
                val t = topics.optJSONObject(i) ?: continue
                val txt = t.optString("Text")
                val url = t.optString("FirstURL")
                if (txt.isNotBlank()) sb.append("- ").append(clean(txt)).append('\n').append("  ").append(url).append('\n')
            }
            if (sb.isNotBlank()) return sb.toString().trim()
        } catch (_: Exception) {
        }
        return "Sin resultados de búsqueda para: $query"
    }

    private fun getText(url: String, limit: Int): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36")
        val s = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        return if (s.length > limit) s.substring(0, limit) else s
    }

    private fun clean(s: String): String = s
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun timeNow(): String {
        val fmt = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy, HH:mm:ss z", Locale.getDefault())
        return fmt.format(Date())
    }

    private fun deviceInfo(ctx: Context): String {
        val dm = ctx.resources.displayMetrics
        val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0) level * 100 / scale else -1
        val charging = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING
        return buildString {
            append("Fabricante: ").append(Build.MANUFACTURER).append('\n')
            append("Modelo: ").append(Build.MODEL).append('\n')
            append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Aplicación: Enjambre 1.0.0\n")
            append("Pantalla: ").append(dm.widthPixels).append("x").append(dm.heightPixels).append(" px @ ").append(dm.densityDpi).append(" dpi\n")
            if (pct >= 0) append("Batería: ").append(pct).append('%').append(if (charging) " (cargando)" else "").append('\n')
            append("Idioma: ").append(Locale.getDefault().toLanguageTag())
        }
    }

    private fun listApps(ctx: Context): String {
        val pm = ctx.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val sb = StringBuilder()
        apps.sortedBy { pm.getApplicationLabel(it).toString().lowercase() }.take(250).forEach {
            sb.append(pm.getApplicationLabel(it)).append(" — ").append(it.packageName).append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun openUrl(ctx: Context, url: String): String {
        if (url.isBlank()) return "ERROR: falta url"
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        return "OK: abierto $url"
    }

    private fun shareText(ctx: Context, text: String): String {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        ctx.startActivity(Intent.createChooser(send, "Compartir con").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "OK: menú de compartir abierto"
    }

    private fun onMain(block: () -> String): String {
        var out = ""
        val latch = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            try {
                out = block()
            } catch (e: Exception) {
                out = "ERROR: ${e.message}"
            } finally {
                latch.countDown()
            }
        }
        latch.await(6, TimeUnit.SECONDS)
        return out
    }

    private fun clipboardGet(ctx: Context): String = onMain {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        if (clip == null || clip.itemCount == 0) "(portapapeles vacío)"
        else clip.getItemAt(0).coerceToText(ctx).toString()
    }

    private fun clipboardSet(ctx: Context, text: String): String = onMain {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Enjambre", text))
        "OK: copiado al portapapeles"
    }

    private fun notify(ctx: Context, title: String, body: String): String {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return "ERROR: permiso de notificaciones no concedido. Actívalo en los ajustes de la app."
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "enjambre"
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(channel, "Agentes", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel) else Notification.Builder(ctx)
        builder.setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title.ifBlank { "Enjambre" })
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
        try {
            nm.notify(System.currentTimeMillis().toInt(), builder.build())
            return "OK: notificación enviada"
        } catch (e: Exception) {
            return "ERROR: ${e.message}"
        }
    }

    private fun shell(agent: Agent, command: String, timeoutSec: Int): String {
        if (command.isBlank()) return "ERROR: falta el comando"
        val timeout = timeoutSec.coerceIn(1, 120)
        val ws = Store.workspace(agent.id)
        val pb = ProcessBuilder("/system/bin/sh", "-c", command)
            .directory(ws)
            .redirectErrorStream(true)
        val proc = pb.start()
        val sb = StringBuilder()
        val reader = Thread {
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { if (sb.length < 120_000) sb.append(it).append('\n') }
                }
            } catch (_: Exception) {
            }
        }
        reader.start()
        val deadline = System.currentTimeMillis() + timeout * 1000L
        var exited = false
        while (System.currentTimeMillis() < deadline) {
            try {
                proc.exitValue()
                exited = true
                break
            } catch (_: IllegalThreadStateException) {
                Thread.sleep(80)
            }
        }
        if (!exited) {
            proc.destroyForcibly()
            return "ERROR: tiempo de espera agotado (${timeout}s)\n${sb.toString().take(2000)}"
        }
        reader.join(2000)
        val code = proc.exitValue()
        val out = sb.toString().trimEnd()
        return "exit=$code\n${out.ifBlank { "(sin salida)" }}"
    }

    private fun humanSize(b: Long): String = when {
        b >= 1_048_576 -> String.format("%.1fM", b / 1_048_576.0)
        b >= 1024 -> String.format("%.0fK", b / 1024.0)
        else -> "${b}B"
    }

    fun checkPermissionHint(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return "Las notificaciones están desactivadas. Actívalas en Ajustes de la app."
        }
        return ""
    }
}
