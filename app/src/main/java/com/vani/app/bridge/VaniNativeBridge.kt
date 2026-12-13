package com.vani.app.bridge
​import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.vani.app.BuildConfig
import com.vani.app.MainActivity
import com.vani.app.VaniApp
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.pipeline.HybridPipeline
import com.vani.app.pipeline.PipelineSpan
import com.vani.app.service.VaniForegroundService
import com.vani.app.service.VaniMediaListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue
​class VaniNativeBridge(
private val activity: MainActivity,
private val webView: WebView
) {
private val app: VaniApp get() = VaniApp.instance
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val uiQueue = ConcurrentLinkedQueue<String>()
​private var listenerAttached = false
​private val pipelineListener = object : HybridPipeline.Listener {
override fun onLiveStateChanged(live: Boolean, micActive: Boolean) {
emit("live", live)
emit("liveMic", micActive)
}
​override fun onLiveModeChanged(mode: Int) {
emit("liveMode", mode)
}
​override fun onStatusChanged(status: String) {
emit("liveStatus", status)
}
​override fun onChatUpdated(messages: JSONArray) {
emit("liveChat", messages)
}
​override fun onPipeStateChanged(state: JSONObject) {
emit("pipeState", state)
}
​override fun onTelemetrySpan(span: PipelineSpan) {
emit("telemetry", span.toJson())
}
}
​fun attachLiveListeners() {
if (!listenerAttached) {
app.pipeline.addListener(pipelineListener)
listenerAttached = true
}
}
​fun detachLiveListeners() {
if (listenerAttached) {
app.pipeline.removeListener(pipelineListener)
listenerAttached = false
}
}
​fun emit(event: String, payload: Any?) {
val jsVal = when (payload) {
null -> "null"
is Boolean, is Int, is Long, is Float, is Double -> payload.toString()
is JSONObject, is JSONArray -> payload.toString()
else -> JSONObject.quote(payload.toString())
}
val script = "window.__vani && window.__vani.ev(${JSONObject.quote(event)},$jsVal);"
activity.runOnUiThread {
webView.evaluateJavascript(script, null)
}
}
​private fun resolve(id: Int, ok: Boolean, payload: Any?) {
val jsVal = when (payload) {
null -> "null"
is Boolean, is Int, is Long, is Float, is Double -> payload.toString()
is JSONObject, is JSONArray -> payload.toString()
else -> JSONObject.quote(payload.toString())
}
val script = "window.__vani && window.__vani.res($id, $ok,$jsVal);"
activity.runOnUiThread {
webView.evaluateJavascript(script, null)
}
}
​@JavascriptInterface
fun setStatusBarBg(hex: String) {
activity.applyStatusBarColor(hex)
}
​@JavascriptInterface
fun topInsetPx(): Int = activity.topInsetPx
​@JavascriptInterface
fun bottomInsetPx(): Int = activity.bottomInsetPx
​@JavascriptInterface
fun uiSource(): String = "assets/ui/index.html"
​@JavascriptInterface
fun powerSave(): Boolean {
val pm = activity.getSystemService(PowerManager::class.java)
return pm?.isPowerSaveMode == true
}
​@JavascriptInterface
fun uiPoll(): String {
val sb = StringBuilder()
while (true) {
val next = uiQueue.poll() ?: break
if (sb.isNotEmpty()) sb.append('\n')
sb.append(next)
}
return sb.toString()
}
​@JavascriptInterface
fun call(id: Int, method: String, argsJson: String) {
scope.launch {
try {
val args = if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
val result = dispatch(method, args)
resolve(id, true, result)
} catch (t: Throwable) {
resolve(id, false, t.message ?: t.javaClass.simpleName)
}
}
}
​private fun dispatch(method: String, args: JSONObject): Any? {
return when (method) {
"boot" -> buildBootPayload()
"prefs" -> app.prefs.toJson()
"setPref" -> {
val key = args.optString("key")
val value = args.opt("value")
app.prefs.set(key, value)
applyPrefSideEffects(key)
app.prefs.toJson()
}
"saveKey" -> {
val key = args.optString("key").trim()
app.prefs.setGeminiApiKey(key)
if (key.isNotEmpty()) {
app.geminiLive.prewarm()
}
JSONObject().apply {
put("status", if (key.isNotEmpty()) "Saved · Warming Gemini 4 Live WSS" else "Cleared")
put("models", JSONArray())
}
}
"perms" -> buildPermsArray()
"requestPerm" -> {
requestPermission(args.optString("id"))
true
}
"health" -> buildHealthJson()
"data" -> app.appData.toJson()
"installed" -> app.appData.listInstalledApps()
"addApp" -> {
app.appData.addApp(
packageName = args.optString("p"),
label = args.optString("label"),
manual = args.optBoolean("manual", false)
)
null
}
"removeApp" -> {
app.appData.removeApp(args.optString("p"))
true
}
"launchApp" -> {
val pkg = args.optString("p")
app.systemActions.launchPackage(pkg)
}
"instantGet" -> app.controlsRegistry.toJson()
"instantSet" -> {
if (args.optBoolean("reset", false)) {
app.controlsRegistry.resetDefaults()
} else {
app.controlsRegistry.updateFromJson(args)
}
app.fastPaths.rebuildIndex()
app.controlsRegistry.toJson()
}
"liveStart", "liveStartLocal", "listen" -> {
startLiveSession()
true
}
"liveStop", "stop" -> {
app.pipeline.stop()
VaniForegroundService.stop(activity)
true
}
"liveMic" -> {
app.pipeline.toggleMic()
true
}
"liveSend" -> {
val text = args.optString("text").trim()
if (text.isNotEmpty()) {
app.pipeline.submitTextCommand(text)
}
true
}
"liveState" -> app.pipeline.isRunning
"liveChat" -> app.pipeline.chatHistoryJson()
"clearLive" -> {
app.pipeline.clearChat()
true
}
"telemetryGet" -> JSONObject().apply {
put("logs", app.telemetry.logsJson())
put("pipe", app.pipeline.currentPipeStateJson())
}
"telemetryClear" -> {
app.telemetry.clear()
true
}
"pipeWarmWss" -> {
app.geminiLive.prewarm()
true
}
"pipeBench" -> {
app.pipeline.runBenchmark()
true
}
"todosGet" -> app.todos.getJson()
"todosSave" -> {
val data = args.optJSONObject("data") ?: args
app.todos.saveJson(data)
}
"deviceStats" -> app.stats.collectJson()
"openUsageSettings" -> {
activity.runOnUiThread {
val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
activity.startActivity(i)
}
true
}
"timerState" -> app.timers.stateJson()
"timerCtl" -> {
val action = args.optString("a")
when (action) {
"pause" -> app.timers.togglePause()
"restart" -> app.timers.restart()
"stop" -> app.timers.stop()
"blackout" -> activity.runOnUiThread { app.blackoutController.show() }
}
app.timers.stateJson()
}
"openBlackout" -> {
activity.runOnUiThread { app.blackoutController.show() }
true
}
"toggleOverlay" -> {
activity.runOnUiThread {
if (app.overlayManager.isOverlayVisible) {
app.overlayManager.hideFloatingPill()
} else {
app.overlayManager.showFloatingPill()
}
}
true
}
"media" -> VaniMediaListener.currentMediaJson(activity)
"mediaCtl" -> {
VaniMediaListener.control(activity, args.optString("c"), args.optLong("ms", 0L))
true
}
"clearError" -> true
"uiInfo" -> JSONObject().put("source", "assets/ui/index.html")
else -> null
}
}
​private fun startLiveSession() {
if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
!= PackageManager.PERMISSION_GRANTED
) {
ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
emit("toast", "Grant microphone permission to start Oboe pipe")
return
}
VaniForegroundService.start(activity)
app.pipeline.start()
}
​private fun applyPrefSideEffects(key: String) {
when (key) {
"vadThresholdDb" -> app.oboeMic.setVadThreshold(app.prefs.vadThresholdDb)
"warmWss" -> if (app.prefs.warmWss && app.prefs.hasGeminiKey()) app.geminiLive.prewarm()
"floatingButton" -> activity.runOnUiThread {
if (app.prefs.floatingButton) app.overlayManager.showFloatingPill()
else app.overlayManager.hideFloatingPill()
}
"overlayBg", "overlayOpacity", "overlayOrb", "overlayText", "overlayWidth", "overlayRadius", "overlayOutline", "accent" -> {
activity.runOnUiThread {
app.overlayManager.applyPrefsStyle()
app.blackoutController.syncStyle()
}
}
"widgets" -> activity.runOnUiThread { app.blackoutController.syncStyle() }
}
}
​private fun buildBootPayload(): JSONObject {
return JSONObject().apply {
put("topInsetPx", activity.topInsetPx)
put("bottomInsetPx", activity.bottomInsetPx)
put("version", BuildConfig.VERSION_NAME)
put("flavorAll", true)
put("prefs", app.prefs.toJson())
put("perms", buildPermsArray())
put("health", buildHealthJson())
put("data", app.appData.toJson())
put("pipe", app.pipeline.currentPipeStateJson())
put("logs", app.telemetry.logsJson())
}
}
​private fun buildHealthJson(): JSONObject {
val accConnected = VaniAccessibilityService.instance != null
return JSONObject().apply {
put("connected", accConnected)
put("enabledInSettings", accConnected)
put("show", !accConnected)
put("headline", "Enable Vani Accessibility Service")
put("steps", JSONArray().apply {
put("Open Android Accessibility settings")
put("Select Downloaded apps -> Vani")
put("Turn on Use Vani for 120Hz touch & UiMap")
})
put("restarts24h", 0)
put("lines", JSONArray())
}
}
​private fun buildPermsArray(): JSONArray {
val micGranted = ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
val accGranted = VaniAccessibilityService.instance != null
val overlayGranted = Settings.canDrawOverlays(activity)
val notifGranted = if (Build.VERSION.SDK_INT >= 33) {
ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
} else true
val mediaGranted = VaniMediaListener.isEnabled(activity)
​fun item(id: String, title: String, why: String, group: String, granted: Boolean) =
JSONObject().apply {
put("id", id)
put("title", title)
put("why", why)
put("group", group)
put("granted", granted)
}
​return JSONArray().apply {
put(item("accessibility", "Accessibility service", "100% accurate UiMap SparseArray taps & 120Hz gestures.", "core", accGranted))
put(item("mic", "Microphone", "Zero-copy Oboe 16kHz PCM hardware mic pipe.", "core", micGranted))
put(item("overlay", "Display over apps", "Floating pill, blackout mode & 10 multi-cursors.", "core", overlayGranted))
put(item("notif", "Notifications", "Keep low-latency foreground service alive.", "ondemand", notifGranted))
put(item("media", "Media access", "Now-playing card & instant playback controls.", "ondemand", mediaGranted))
}
}
​private fun requestPermission(id: String) {
activity.runOnUiThread {
when (id) {
"mic" -> ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
"notif" -> if (Build.VERSION.SDK_INT >= 33) {
ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
}
"accessibility" -> activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
"overlay" -> activity.startActivity(
Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)
"media" -> activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
}
}
}
