package com.vani.app.overlay
​import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import com.vani.app.VaniApp
import com.vani.app.data.PrefsStore
import org.json.JSONObject
​class OverlayManager(
private val context: Context,
private val prefs: PrefsStore
) {
private val wm = context.getSystemService(WindowManager::class.java)
private val mainHandler = Handler(Looper.getMainLooper())
​private var pillWebView: WebView? = null
private var pillParams: WindowManager.LayoutParams? = null
private var cursorView: MultiCursorView? = null
​@Volatile
var isOverlayVisible: Boolean = false
private set
​inner class OverlayBridge {
@JavascriptInterface
fun dragBy(dx: Int, dy: Int) {
mainHandler.post {
val lp = pillParams ?: return@post
val view = pillWebView ?: return@post
lp.x += dx
lp.y += dy
try {
wm.updateViewLayout(view, lp)
} catch (_: Throwable) {
}
}
}
​@JavascriptInterface
fun toggleMic() {
val p = VaniApp.instance.pipeline
if (p.isRunning) p.stop() else p.start()
}
​@JavascriptInterface
fun openBlackout() {
mainHandler.post {
VaniApp.instance.blackoutController.show()
}
}
}
​@SuppressLint("SetJavaScriptEnabled")
fun showFloatingPill() {
if (!Settings.canDrawOverlays(context)) return
mainHandler.post {
if (pillWebView != null) {
isOverlayVisible = true
return@post
}
val wv = WebView(context).apply {
setBackgroundColor(Color.TRANSPARENT)
settings.javaScriptEnabled = true
settings.domStorageEnabled = true
settings.cacheMode = WebSettings.LOAD_NO_CACHE
addJavascriptInterface(OverlayBridge(), "OV")
loadUrl("file:///android_asset/ui/overlay.html")
}
​val lp = WindowManager.LayoutParams(
WindowManager.LayoutParams.WRAP_CONTENT,
WindowManager.LayoutParams.WRAP_CONTENT,
WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
PixelFormat.TRANSLUCENT
).apply {
gravity = Gravity.TOP or Gravity.START
x = 32
y = 220
}
​try {
wm.addView(wv, lp)
pillWebView = wv
pillParams = lp
isOverlayVisible = true
mainHandler.postDelayed({ applyPrefsStyle() }, 250L)
} catch (_: Throwable) {
}
}
}
​fun hideFloatingPill() {
mainHandler.post {
val view = pillWebView ?: return@post
try {
wm.removeView(view)
} catch (_: Throwable) {
}
view.destroy()
pillWebView = null
pillParams = null
isOverlayVisible = false
}
}
​fun applyPrefsStyle() {
val cfg = prefs.toJson().toString()
mainHandler.post {
cursorView?.setAccentHex(prefs.accent)
pillWebView?.evaluateJavascript("window.__ov && window.__ov.applyStyle($cfg);", null)
}
}
​fun updateOverlayState(mode: Int, route: String, text: String, ms: Float) {
mainHandler.post {
val js = "window.__ov && window.__ov.setState($mode, ${JSONObject.quote(route)}, ${JSONObject.quote(text)}, $ms);"
pillWebView?.evaluateJavascript(js, null)
}
}
​fun updateAudioLevel(level: Float) {
if (!isOverlayVisible) return
mainHandler.post {
pillWebView?.evaluateJavascript("window.__ov && window.__ov.setLevel($level);", null)
}
}
​fun showTapCursor(x: Float, y: Float) {
if (!Settings.canDrawOverlays(context)) return
mainHandler.post {
ensureCursorLayer()?.showTap(x, y)
}
}
​fun showMultiCursors(sampledStrokes: List<List<Pair<Float, Float>>>, durationMs: Long) {
if (!Settings.canDrawOverlays(context)) return
mainHandler.post {
ensureCursorLayer()?.showStrokes(sampledStrokes, durationMs)
}
}
​private fun ensureCursorLayer(): MultiCursorView? {
cursorView?.let { return it }
val view = MultiCursorView(context).apply {
setAccentHex(prefs.accent)
}
val lp = WindowManager.LayoutParams(
WindowManager.LayoutParams.MATCH_PARENT,
WindowManager.LayoutParams.MATCH_PARENT,
WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
PixelFormat.TRANSLUCENT
)
return try {
wm.addView(view, lp)
cursorView = view
view
} catch (_: Throwable) {
null
}
}
}
