package krd.fawj3.callerid

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** The person card is an HTML template (assets/card_template.html, or the user's own design). */
object CardTemplate {
    private const val FILE = "card_template.html"

    /** placeholder → description (shown in «📋 لیستی خانەکان» and DESIGN_GUIDE.md) */
    val PLACEHOLDERS = linkedMapOf(
        "name" to "ناوی تەواو", "phone" to "ژمارەی مۆبایل (هەموو ژمارەکان، بە کۆما)", "rank" to "پلە",
        "z" to "زنجیرە", "sariya" to "سریە", "workplace" to "شوێنکار", "unit" to "یەکە",
        "residence" to "شوێنی نیشتەجێبوون", "group" to "گروپ", "wife" to "هاوسەر (ژمارە)", "children" to "منداڵ (ژمارە)",
        "salary" to "مووچە، ئامادەکراو: 1,234,000 د.ع", "subscription_amount" to "بڕی ئابوونە: 25,000 د.ع",
        "subscription_status" to "باری ئابوونە وەک خۆی (دراوە / نەدراوە …)",
        "subscription_paid" to "true = دراوە، false = نەدراوە، بەتاڵ = نەزانراو",
        "subscription_month" to "مانگی کۆتایی ئابوونە", "note" to "تێبینی",
        "photo" to "وێنە وەک data URI (بۆ <img src>)، بەتاڵ ئەگەر وێنە نەبێت",
        "direction" to "📞 پەیوەندیی هاتوو / 📤 پەیوەندیی دەرچوو / بەتاڵ لەناو ئەپ",
    )

    fun customFile(ctx: Context) = File(ctx.filesDir, FILE)
    fun hasCustom(ctx: Context) = customFile(ctx).exists()
    fun defaultHtml(ctx: Context): String = ctx.assets.open(FILE).use { String(it.readBytes(), Charsets.UTF_8) }
    fun current(ctx: Context): String =
        runCatching { customFile(ctx).takeIf { it.exists() }?.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: defaultHtml(ctx)
    fun setCustom(ctx: Context, html: String) = customFile(ctx).writeText(html)
    fun reset(ctx: Context) { customFile(ctx).delete() }

    fun guideText(): String = buildString {
        append("خانەکانی دیزاینی کارت (HTML):\n\n")
        PLACEHOLDERS.forEach { (k, v) -> append("{{$k}} — $v\n") }
        append("\nwindow.P — هەموو خانەکان وەک JSON بۆ JavaScript، لەگەڵ: P.phones (لیست)، P.upn، P.salary_raw، ")
        append("P.subscription_paid (true/false/null)، P.direction_code (\"in\"/\"out\"/\"\")، P.others (ناوی کەسانی تر کە هەمان ژمارەیان هەیە).\n")
        append("Android.close() — داخستنی کارتەکە.\n")
        append("بەهاکانی {{…}} پێشتر HTML-escape کراون. بەرزی کارتەکە خۆکار دەگیرێت.")
    }

    fun data(ctx: Context, c: Contact, direction: Int, others: List<Contact>, mode: String = "app"): JSONObject {
        val photo = ContactRepo.photoFile(ctx, c)?.let { "data:image/jpeg;base64," + Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }.orEmpty()
        val paid = c.subPaid()
        return JSONObject()
            .put("name", c.name).put("phone", c.phones.joinToString(", ")).put("phones", JSONArray(c.phones))
            .put("rank", c.rank).put("z", Ui.ku(c.z)).put("sariya", c.sariya).put("workplace", c.workplace.ifBlank { c.place })
            .put("unit", c.unit.trim().trim('/').trim()).put("residence", c.residence).put("group", c.group)
            .put("wife", Ui.ku(c.wife)).put("children", Ui.ku(c.children))
            .put("salary", if (c.salary.isBlank()) "" else ContactRepo.money(c.salary)).put("salary_raw", c.salary)
            .put("subscription_amount", if (c.subAmount.isBlank()) "" else ContactRepo.money(c.subAmount))
            .put("subscription_status", c.subStatus)
            .put("subscription_paid", paid ?: JSONObject.NULL)
            .put("subscription_month", if (c.subMonth.isBlank()) "" else Ui.ku(c.subMonth))
            .put("note", c.note).put("photo", photo).put("upn", c.upn)
            .put("direction", when (direction) { Ui.DIR_IN -> "📞 پەیوەندیی هاتوو"; Ui.DIR_OUT -> "📤 پەیوەندیی دەرچوو"; else -> "" })
            .put("direction_code", when (direction) { Ui.DIR_IN -> "in"; Ui.DIR_OUT -> "out"; else -> "" })
            .put("others", JSONArray(others.map { it.name }))
            .put("mode", mode)
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    /** Fills {{placeholders}}, injects window.P first and the size reporter last. */
    fun render(template: String, p: JSONObject): String {
        var html = Regex("\\{\\{\\s*([a-zA-Z_]+)\\s*\\}\\}").replace(template) { m ->
            val k = m.groupValues[1]
            when {
                !p.has(k) -> ""
                k == "photo" -> p.optString(k)
                k == "subscription_paid" -> if (p.isNull(k)) "" else p.optBoolean(k).toString()
                else -> esc(p.optString(k))
            }
        }
        val head = "<script>window.P = ${p.toString().replace("</", "<\\/")};</script>"
        val headTag = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(html)
        html = if (headTag != null) html.substring(0, headTag.range.last + 1) + head + html.substring(headTag.range.last + 1)
        else head + html
        val tail = """<script>(function(){var last=-1;function r(){var b=document.body;if(!b)return;var rc=b.getBoundingClientRect();
            var h=Math.max(b.scrollHeight,rc.bottom+(parseFloat(getComputedStyle(b).marginBottom)||0));h=Math.ceil(h);if(h!==last){last=h;Android.resize(h);}}
            window.__cardMeasure=r;
            window.addEventListener('load',function(){r();setTimeout(r,250);setTimeout(r,1000);
              Array.prototype.forEach.call(document.images,function(i){i.addEventListener('load',r);});});
            if(window.ResizeObserver&&document.body)new ResizeObserver(r).observe(document.body);})();</script>"""
        val end = html.lastIndexOf("</body>", ignoreCase = true)
        return if (end >= 0) html.substring(0, end) + tail + html.substring(end) else html + tail
    }
}

/**
 * A WebView showing the card. onHeight gets the content height in px; onClose is called by Android.close().
 * A custom design that does not draw (error / blank) is replaced by the default one.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class CardWebView(
    ctx: Context, private val c: Contact, private val direction: Int, private val others: List<Contact>,
    private val onClose: () -> Unit, private val mode: String = "app", private val onHeight: (Int) -> Unit,
) : WebView(ctx) {
    /** Calls an optional hook of the design, e.g. cardEnter / cardExit / cardToggle. */
    fun hook(name: String) = evaluateJavascript("window.$name&&window.$name();", null)

    private val main = Handler(Looper.getMainLooper())
    private var usingDefault = !CardTemplate.hasCustom(ctx)
    private var gotHeight = false
    private val density = ctx.resources.displayMetrics.density

    init {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
        addJavascriptInterface(Bridge(), "Android")
        webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean { main.post { onClose() }; return true }
        }
        load()
    }

    private fun load() {
        gotHeight = false
        val tpl = if (usingDefault) CardTemplate.defaultHtml(context) else CardTemplate.current(context)
        val html = runCatching { CardTemplate.render(tpl, CardTemplate.data(context, c, direction, others, mode)) }
            .getOrElse { usingDefault = true; CardTemplate.render(CardTemplate.defaultHtml(context), CardTemplate.data(context, c, direction, others, mode)) }
        loadDataWithBaseURL("https://card.local/", html, "text/html", "UTF-8", null)
        if (!usingDefault) main.postDelayed({ if (!gotHeight) fallback() }, 2500)
    }

    private fun fallback() { if (!usingDefault) { usingDefault = true; load() } }

    inner class Bridge {
        @JavascriptInterface fun close() { main.post { onClose() } }
        @JavascriptInterface fun resize(cssPx: Double) {
            main.post {
                if (cssPx < 40 && !usingDefault) { fallback(); return@post } // blank design → default
                if (cssPx >= 40) gotHeight = true
                onHeight((cssPx * density).toInt() + 2)
            }
        }
    }

    override fun destroy() { main.removeCallbacksAndMessages(null); super.destroy() }
}

/**
 * Banner gestures: swipe up follows the finger and dismisses (distance or speed); a tap is reported
 * as onTap (expand / collapse). Taps still reach the HTML (✕ button).
 */
class SwipeFrame(
    ctx: Context,
    private val canScrollDown: () -> Boolean,
    private val onDrag: (dy: Float) -> Unit,
    private val onRelease: (dy: Float, velocityY: Float) -> Unit,
    private val onTap: () -> Unit,
) : FrameLayout(ctx) {
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f; private var downY = 0f; private var downT = 0L
    private var dragging = false; private var moved = false
    private var vt: android.view.VelocityTracker? = null

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; downT = e.eventTime; dragging = false; moved = false
                vt?.recycle(); vt = android.view.VelocityTracker.obtain().also { it.addMovement(e) }
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e)
                val dx = e.rawX - downX; val dy = e.rawY - downY
                if (abs(dx) > slop || abs(dy) > slop) moved = true
                // upward swipe dismisses, unless the expanded content still has more to scroll
                if (dy < -slop && abs(dy) > abs(dx) && !canScrollDown()) dragging = true
            }
            MotionEvent.ACTION_UP -> if (!moved && e.eventTime - downT < 350) onTap()
        }
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        val dy = e.rawY - downY
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> onDrag(if (dy < 0) dy else dy / 4f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                vt?.computeCurrentVelocity(1000)
                onRelease(dy, vt?.yVelocity ?: 0f)
                vt?.recycle(); vt = null; dragging = false
            }
        }
        return true
    }
}

/** The in-app person card: the HTML card plus native ✏️ / 🗑 buttons under it. */
fun showCardDialog(
    act: android.app.Activity, c: Contact, direction: Int, others: List<Contact>,
    onEdit: (() -> Unit)? = null, onDelete: ((done: () -> Unit) -> Unit)? = null,
) {
    val dlg = android.app.Dialog(act)
    dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
    val box = Ui.vbox(act)
    lateinit var web: CardWebView
    web = CardWebView(act, c, direction, others, onClose = { dlg.dismiss() }, mode = "app") { h ->
        web.layoutParams = web.layoutParams.apply { height = h }
    }
    box.addView(web, android.widget.LinearLayout.LayoutParams(-1, Ui.dp(act, 520)))
    if (onEdit != null || onDelete != null) {
        val row = Ui.hbox(act).apply { setPadding(0, Ui.dp(act, 8), 0, 0) }
        onEdit?.let { row.addView(Ui.button(act, "✏️ دەستکاری") { dlg.dismiss(); it() }, Ui.lp(0, -2, 1f, Ui.dp(act, 3))) }
        onDelete?.let { row.addView(Ui.button(act, "🗑 سڕینەوە", false) { it { dlg.dismiss() } }.apply { setTextColor(Ui.BAD) }, Ui.lp(0, -2, 1f, Ui.dp(act, 3))) }
        box.addView(row)
    }
    dlg.setContentView(android.widget.ScrollView(act).apply { addView(box) })
    dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
    dlg.window?.setLayout((act.resources.displayMetrics.widthPixels * 0.94).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
    dlg.setOnDismissListener { web.destroy() }
    dlg.show()
}
