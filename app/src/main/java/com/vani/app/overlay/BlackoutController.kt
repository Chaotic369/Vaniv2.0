package com.vani.app.overlay
​import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.data.DeviceStatsProvider
import com.vani.app.data.PrefsStore
import com.vani.app.data.TimerManager
import com.vani.app.data.TodoStore
import com.vani.app.service.VaniMediaListener
import org.json.JSONObject
​class BlackoutController(
private val context: Context,
private val prefs: PrefsStore,
private val todos: TodoStore,
private val timers: TimerManager,
private val stats: DeviceStatsProvider
) {
private val wm = context.getSystemService(WindowManager::class.java)
private val mainHandler = Handler(Looper.getMainLooper())
​private var webView: WebView? = null
private var params: WindowManager.LayoutParams? = null
​@Volatile
var isShowing: Boolean = false
private set
​inner class BlackoutBridge {
@JavascriptInterface
fun blackout(on: Boolean) {
if (!on) hide()
}
​@JavascriptInterface
fun stop() {
timers.stop()
mainHandler.post {
webView?.evaluateJavascript("clearTimer();", null)
}
}
​@JavascriptInterface
fun syncState(from: Long, paused: Long, done: Boolean, name: String) {
timers.syncFromBlackout(from, paused, done, name)
}
​@JavascriptInterface
fun focus(on: Boolean) {
mainHandler.post {
val lp = params ?: return@post
val wv = webView ?: return@post
lp.flags = if (on) {
WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
} else {
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
}
try {
wm.updateViewLayout(wv, lp)
} catch (_: Throwable) {
}
}
}
​@JavascriptInterface
fun beep() {
try {
ToneGenerator(AudioManager.STREAM_ALARM, 80).startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
} catch (_: Throwable) {
}
}
​@JavascriptInterface
fun media(): String {
return VaniMediaListener.currentMediaJson(context)?.toString().orEmpty()
}
​@JavascriptInterface
fun ctl(action: String, ms: Long) {
VaniMediaListener.control(context, action, ms)
}
​@JavascriptInterface
fun deviceStats(): String = stats.collectJson().toString()
​@JavascriptInterface
fun todos(): String = todos.everydayTasksJsonString()
​@JavascriptInterface
fun toggleTodo(id: String): String = todos.toggleTodo(id)
​@JavascriptInterface
fun nav(action: String) {
hide()
VaniAccessibilityService.instance?.performGlobalCommand(action)
}
}
​@SuppressLint("SetJavaScriptEnabled")
fun show() {
if (!Settings.canDrawOverlays(context)) return
mainHandler.post {
if (webView != null) {
isShowing = true
syncStyle()
return@post
}
​val wv = WebView(context).apply {
setBackgroundColor(Color.TRANSPARENT)
settings.javaScriptEnabled = true
settings.domStorageEnabled = true
settings.cacheMode = WebSettings.LOAD_NO_CACHE
addJavascriptInterface(BlackoutBridge(), "N")
loadUrl("file:///android_asset/ui/blackout.html")
}
​val lp = WindowManager.LayoutParams(
WindowManager.LayoutParams.MATCH_PARENT,
WindowManager.LayoutParams.MATCH_PARENT,
WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
PixelFormat.TRANSLUCENT
)
​try {
wm.addView(wv, lp)
webView = wv
params = lp
isShowing = true
mainHandler.postDelayed({
syncStyle()
val t = timers.stateJson()
if (t.optBoolean("active", false)) {
wv.evaluateJavascript(
"syncTimer(${JSONObject.quote(t.optString("type", "timer"))}, ${t.optLong("len")}, ${t.optLong("from")}, ${t.optLong("paused")}, ${JSONObject.quote(t.optString("label"))}, ${t.optBoolean("done")});",
null
)
} else {
wv.evaluateJavascript("clearTimer();", null)
}
wv.evaluateJavascript("black(true, 0, 0);", null)
}, 220L)
} catch (_: Throwable) {
}
}
}
​fun hide() {
mainHandler.post {
val wv = webView ?: return@post
try {
wv.evaluateJavascript("black(false, 0, 0);", null)
wm.removeView(wv)
} catch (_: Throwable) {
}
wv.destroy()
webView = null
params = null
isShowing = false
}
}
​fun syncStyle() {
mainHandler.post {
val wv = webView ?: return@post
wv.evaluateJavascript("accent({JSONObject.quote(prefs.accent)});", null)
wv.evaluateJavascript("wstyle({JSONObject.quote(prefs.widgets)});", null)
}
}
​fun updateOrbLevel(level: Float) {
if (!isShowing) return
mainHandler.post {
webView?.evaluateJavascript("orbLvl($level);", null)
}
}
}
