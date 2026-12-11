package com.bjzr.enjambre

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import android.view.View

object Markdown {
    private val master = Regex("""\*\*(.+?)\*\*|`([^`\n]+)`|\[([^\]\n]+)\]\((https?://[^)\s]+)\)""")
    private val header = Regex("""^(#{1,4})\s+(.*)$""")

    fun render(ctx: Context, src: String): CharSequence {
        val sb = SpannableStringBuilder()
        val parts = src.split("```")
        parts.forEachIndexed { index, part ->
            if (index % 2 == 1) {
                var code = part
                val nl = code.indexOf('\n')
                if (nl in 1..40 && !code.substring(0, nl).contains(' ')) code = code.substring(nl + 1)
                if (sb.isNotEmpty()) sb.append("\n")
                val start = sb.length
                sb.append(code.trimEnd())
                if (sb.length > start) {
                    sb.setSpan(TypefaceSpan("monospace"), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(BackgroundColorSpan(C.raised), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(RelativeSizeSpan(0.92f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                sb.append("\n")
            } else {
                appendInline(ctx, sb, part)
            }
        }
        return sb
    }

    private fun appendInline(ctx: Context, sb: SpannableStringBuilder, s: String) {
        var last = 0
        for (m in master.findAll(s)) {
            if (m.range.first > last) appendPlain(sb, s.substring(last, m.range.first))
            val g = m.groups
            if (g[1] != null) {
                val st = sb.length
                sb.append(g[1]!!.value)
                sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (g[2] != null) {
                val st = sb.length
                sb.append(g[2]!!.value)
                sb.setSpan(TypefaceSpan("monospace"), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(BackgroundColorSpan(C.raised), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (g[3] != null && g[4] != null) {
                val label = g[3]!!.value
                val url = g[4]!!.value
                val st = sb.length
                sb.append(label)
                val en = sb.length
                sb.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                        }
                    }
                }, st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            last = m.range.last + 1
        }
        if (last < s.length) appendPlain(sb, s.substring(last))
    }

    private fun appendPlain(sb: SpannableStringBuilder, s: String) {
        val lines = s.split("\n")
        lines.forEachIndexed { idx, line ->
            if (idx > 0) sb.append("\n")
            val h = header.find(line)
            if (h != null) {
                val st = sb.length
                sb.append(h.groupValues[2])
                if (sb.length > st) {
                    sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(RelativeSizeSpan(1.14f), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            } else {
                sb.append(line)
            }
        }
    }
}
