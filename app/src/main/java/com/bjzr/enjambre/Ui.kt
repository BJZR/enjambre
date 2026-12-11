package com.bjzr.enjambre

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object C {
    val bg = 0xFF0B0C10.toInt()
    val surface = 0xFF14161C.toInt()
    val raised = 0xFF1B1E26.toInt()
    val line = 0xFF2A2F3A.toInt()
    val text = 0xFFECEEF5.toInt()
    val muted = 0xFF9AA1B2.toInt()
    val dim = 0xFF6D7484.toInt()
    val accent = 0xFF7C8CFF.toInt()
    val accentSoft = 0xFF232744.toInt()
    val violet = 0xFFB99CFF.toInt()
    val green = 0xFF56D9A3.toInt()
    val greenSoft = 0xFF13312A.toInt()
    val red = 0xFFFF7A8A.toInt()
    val redSoft = 0xFF3A1A22.toInt()
    val amber = 0xFFFFC66D.toInt()
}

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.statusBarHeight(): Int {
    val id = resources.getIdentifier("status_bar_height", "dimen", "android")
    return if (id > 0) resources.getDimensionPixelSize(id) else dp(24f)
}

fun rounded(
    ctx: Context,
    color: Int,
    radiusDp: Float,
    strokeDp: Float = 0f,
    strokeColor: Int = 0
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = ctx.dpf(radiusDp)
    setColor(color)
    if (strokeDp > 0f) setStroke(ctx.dp(strokeDp), strokeColor)
}

fun ripple(ctx: Context, bg: GradientDrawable, color: Int = 0x33FFFFFF): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(color), bg, null)

fun text(
    ctx: Context,
    value: CharSequence,
    size: Float = 15f,
    color: Int = C.text,
    bold: Boolean = false,
    mono: Boolean = false
): TextView = TextView(ctx).apply {
    text = value
    textSize = size
    setTextColor(color)
    if (bold) setTypeface(typeface, Typeface.BOLD)
    if (mono) typeface = Typeface.MONOSPACE
    includeFontPadding = false
    setLineSpacing(ctx.dpf(2f), 1f)
}

fun input(
    ctx: Context,
    hint: String,
    value: String = "",
    multiline: Boolean = false,
    password: Boolean = false
): EditText = EditText(ctx).apply {
    this.hint = hint
    setText(value)
    textSize = 15f
    setTextColor(C.text)
    setHintTextColor(C.dim)
    background = rounded(ctx, C.raised, 12f, 1f, C.line)
    setPadding(ctx.dp(13f), ctx.dp(11f), ctx.dp(13f), ctx.dp(11f))
    includeFontPadding = false
    if (multiline) {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        gravity = Gravity.TOP or Gravity.START
        minLines = 4
        maxLines = 12
    } else {
        inputType = InputType.TYPE_CLASS_TEXT
        isSingleLine = true
    }
    if (password) {
        inputType = inputType or InputType.TYPE_TEXT_VARIATION_PASSWORD
        typeface = Typeface.MONOSPACE
    }
}

fun pill(
    ctx: Context,
    label: String,
    fg: Int = C.text,
    bg: Int = C.raised,
    size: Float = 13.5f,
    onClick: (() -> Unit)? = null
): TextView = text(ctx, label, size, fg, true).apply {
    background = ripple(ctx, rounded(ctx, bg, 999f, 1f, C.line))
    setPadding(ctx.dp(14f), ctx.dp(8f), ctx.dp(14f), ctx.dp(8f))
    if (onClick != null) {
        isClickable = true
        setOnClickListener { onClick() }
    }
}

fun primaryButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
    pill(ctx, label, Color.WHITE, C.accent, 15f, onClick).apply {
        setPadding(ctx.dp(18f), ctx.dp(12f), ctx.dp(18f), ctx.dp(12f))
        background = ripple(ctx, rounded(ctx, C.accent, 13f), 0x44FFFFFF)
    }

fun accentButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
    pill(ctx, label, C.accent, C.accentSoft, 14f, onClick).apply {
        setPadding(ctx.dp(16f), ctx.dp(11f), ctx.dp(16f), ctx.dp(11f))
    }

fun ghostButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
    pill(ctx, label, C.muted, C.surface, 14f, onClick)

fun spacer(ctx: Context, h: Float): View = View(ctx).apply {
    layoutParams = LinearLayout.LayoutParams(1, ctx.dp(h))
}

fun divider(ctx: Context): View = View(ctx).apply {
    setBackgroundColor(C.line)
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
        topMargin = ctx.dp(10f)
        bottomMargin = ctx.dp(10f)
    }
}

fun setupWindow(activity: android.app.Activity, fullscreenPadding: Boolean = true) {
    val w = activity.window
    w.statusBarColor = C.bg
    w.navigationBarColor = C.bg
    if (Build.VERSION.SDK_INT >= 23) {
        @Suppress("DEPRECATION")
        w.decorView.systemUiVisibility = 0
    }
}

fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

fun sheet(ctx: Context, title: String, build: LinearLayout.() -> Unit): Dialog {
    val d = Dialog(ctx)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val wrap = FrameLayout(ctx)
    wrap.setPadding(ctx.dp(10f), ctx.dp(8f), ctx.dp(10f), ctx.dp(14f))
    val card = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(ctx, C.surface, 22f, 1f, C.line)
        setPadding(ctx.dp(16f), ctx.dp(15f), ctx.dp(16f), ctx.dp(8f))
    }
    if (title.isNotEmpty()) {
        card.addView(text(ctx, title, 18f, C.text, true))
        card.addView(spacer(ctx, 10f))
    }
    val scroll = ScrollView(ctx).apply { isFillViewport = false }
    val inner = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        build()
    }
    scroll.addView(inner, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    wrap.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    d.setContentView(wrap)
    d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    d.window?.setGravity(Gravity.BOTTOM)
    d.show()
    val max = (ctx.resources.displayMetrics.heightPixels * 0.86f).toInt()
    card.post {
        if (card.height > max) {
            val extra = card.height - max
            val target = (scroll.height - extra).coerceAtLeast(max / 2)
            scroll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, target)
            scroll.requestLayout()
        }
    }
    return d
}

fun confirm(
    ctx: Context,
    title: String,
    message: String,
    okLabel: String = "Aceptar",
    danger: Boolean = false,
    onOk: () -> Unit
) {
    var dialog: Dialog? = null
    dialog = sheet(ctx, title) {
        addView(text(ctx, message, 14.5f, C.muted))
        addView(spacer(ctx, 16f))
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        row.addView(ghostButton(ctx, "Cancelar") { dialog?.dismiss() })
        row.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(ctx.dp(8f), 1) })
        row.addView(pill(ctx, okLabel, Color.WHITE, if (danger) C.red else C.accent, 14f) {
            dialog?.dismiss()
            onOk()
        })
        addView(row)
    }
}

fun formatTokens(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1000 -> String.format("%.1fK", n / 1000.0)
    else -> n.toString()
}

fun shortDate(ts: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - ts
    return when {
        diff < 60_000 -> "ahora"
        diff < 3_600_000 -> "${diff / 60_000} min"
        diff < 86_400_000 -> "${diff / 3_600_000} h"
        else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(ts))
    }
}

fun markdownHighlight(): Int = C.violet
