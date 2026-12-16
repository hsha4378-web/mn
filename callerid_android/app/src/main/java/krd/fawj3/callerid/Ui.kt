package krd.fawj3.callerid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

object Ui {
    const val BG = 0xFF080C12.toInt()
    const val CARD = 0xFF111A26.toInt()
    const val CARD2 = 0xFF0E1621.toInt()
    const val ACCENT = 0xFF22D3EE.toInt()
    const val TEXT = 0xFFE6EDF3.toInt()
    const val MUTED = 0xFF8B9BB0.toInt()
    const val OK = 0xFF34D399.toInt()
    const val BAD = 0xFFF87171.toInt()

    fun dp(ctx: Context, v: Number): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun ku(n: Any?): String = n.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")

    fun bg(ctx: Context, color: Int, radiusDp: Int = 16, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(ctx, radiusDp).toFloat()
        stroke?.let { setStroke(dp(ctx, 1.5f), it) }
    }

    fun text(ctx: Context, s: String, sp: Float = 15f, color: Int = TEXT, bold: Boolean = false, center: Boolean = false) =
        TextView(ctx).apply {
            text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = if (center) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
            textDirection = View.TEXT_DIRECTION_ANY_RTL
        }

    fun button(ctx: Context, s: String, filled: Boolean = true, onClick: () -> Unit) = Button(ctx).apply {
        text = s; isAllCaps = false; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(if (filled) BG else ACCENT)
        background = bg(ctx, if (filled) ACCENT else Color.TRANSPARENT, 12, if (filled) null else ACCENT)
        setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0)
        minHeight = dp(ctx, 44); minimumHeight = dp(ctx, 44)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    fun lp(w: Int, h: Int, weight: Float = 0f, margin: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(margin, margin, margin, margin) }

    fun vbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
    fun hbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }

    fun loadBitmap(file: File?, maxPx: Int): Bitmap? {
        if (file == null) return null
        return runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
        }.getOrNull()
    }

    /** Centre-cropped circle. */
    fun round(src: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val side = minOf(src.width, src.height)
        // keep the top part of tall portraits (faces are usually near the top)
        val sx = (src.width - side) / 2; val sy = ((src.height - side) / 4).coerceAtLeast(0)
        val crop = Bitmap.createScaledBitmap(Bitmap.createBitmap(src, sx, sy, side, side), size, size, true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(crop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, paint)
        return out
    }

    /** Round photo, or a circle with the first letter when there is no photo. */
    fun avatar(ctx: Context, c: Contact, sizeDp: Int, ring: Boolean): View {
        val size = dp(ctx, sizeDp)
        val bmp = loadBitmap(ContactRepo.photoFile(ctx, c), size)
        return if (bmp != null) ImageView(ctx).apply {
            setImageBitmap(round(bmp, size))
            if (ring) { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dp(ctx, 3), ACCENT) }; setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3)) }
        } else TextView(ctx).apply {
            text = c.name.trim().take(1); gravity = Gravity.CENTER; setTextColor(ACCENT)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, size * 0.42f); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(CARD2); setStroke(dp(ctx, if (ring) 3 else 1), ACCENT) }
        }
    }

    const val DIR_NONE = 0
    const val DIR_IN = 1
    const val DIR_OUT = 2

}
