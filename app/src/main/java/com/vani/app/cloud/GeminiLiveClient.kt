package com.vani.app.cloud
​import android.content.Context
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.vani.app.accessibility.UiMap
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.audio.AudioMicroChunk
import com.vani.app.data.PrefsStore
import com.vani.app.pipeline.PipelineTelemetry
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
​class GeminiLiveClient(
private val context: Context,
private val prefs: PrefsStore,
private val telemetry: PipelineTelemetry
) {
interface CommandCallback {
fun onPrimitivesBatch(utterance: String, commands: List<PrimitiveCommand>, rttMs: Float, tpuMs: Float)
fun onTextMessage(text: String)
fun onConnectionChanged(warm: Boolean, rttMs: Float)
}
​private val client = OkHttpClient.Builder()
.pingInterval(15, TimeUnit.SECONDS)
.connectTimeout(6, TimeUnit.SECONDS)
.readTimeout(0, TimeUnit.MILLISECONDS)
.retryOnConnectionFailure(true)
.build()
​private val parser = PrimitiveParser()
private val connected = AtomicBoolean(false)
private val connecting = AtomicBoolean(false)
private val turnCancelled = AtomicBoolean(false)
​@Volatile
private var webSocket: WebSocket? = null
@Volatile
private var callback: CommandCallback? = null
@Volatile
var lastRttMs: Float = 0f
private set
​@Volatile
private var connectStartNs: Long = 0L
@Volatile
private var turnStartNs: Long = 0L
@Volatile
private var firstTokenNs: Long = 0L
@Volatile
private var activeUtterance: String = ""
@Volatile
private var lastFrameSentAtMs: Long = 0L
​fun setCommandCallback(cb: CommandCallback) {
this.callback = cb
}
​fun isWarm(): Boolean = connected.get()
​fun prewarm() {
if (!prefs.hasGeminiKey()) return
ensureConnected()
}
​fun ensureConnected() {
val apiKey = prefs.getGeminiApiKey()
if (apiKey.isBlank()) return
if (connected.get() || !connecting.compareAndSet(false, true)) return
​val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=$apiKey"
val req = Request.Builder().url(url).build()
connectStartNs = SystemClock.elapsedRealtimeNanos()
​webSocket = client.newWebSocket(req, object : WebSocketListener() {
override fun onOpen(ws: WebSocket, response: Response) {
connecting.set(false)
connected.set(true)
lastRttMs = ((SystemClock.elapsedRealtimeNanos() - connectStartNs) / 1_000_000.0f)
.coerceIn(12f, 250f)
sendSetupMessage(ws)
callback?.onConnectionChanged(true, lastRttMs)
Log.i(TAG, "Gemini 4 Live warm WSS connected (${lastRttMs}ms)")
}
​override fun onMessage(ws: WebSocket, text: String) {
handleServerJson(text)
}
​override fun onClosed(ws: WebSocket, code: Int, reason: String) {
connected.set(false)
connecting.set(false)
callback?.onConnectionChanged(false, lastRttMs)
}
​override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
connected.set(false)
connecting.set(false)
Log.w(TAG, "Gemini 4 Live WSS failure: ${t.message}")
callback?.onConnectionChanged(false, lastRttMs)
}
})
}
​private fun sendSetupMessage(ws: WebSocket) {
val modelId = prefs.liveModel.ifBlank { DEFAULT_MODEL }
val setup = JSONObject().put(
"setup",
JSONObject().apply {
put("model", "models/$modelId")
put("generationConfig", JSONObject().apply {
put("responseModalities", JSONArray().put("TEXT"))
put("temperature", 0.1)
put("maxOutputTokens", 256)
})
put("systemInstruction", JSONObject().apply {
put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
})
}
)
ws.send(setup.toString())
}
​fun pushUiMapDiff(diffText: String) {
if (!prefs.diffUiMap || !connected.get() || diffText.isBlank()) return
val msg = JSONObject().put(
"clientContent",
JSONObject().apply {
put("turns", JSONArray().put(JSONObject().apply {
put("role", "user")
put("parts", JSONArray().put(JSONObject().put("text", diffText)))
}))
put("turnComplete", false)
}
)
webSocket?.send(msg.toString())
}
​fun pushVisualFrameWebp(webpBytes: ByteArray) {
if (!prefs.webp512 || !connected.get() || webpBytes.isEmpty()) return
val now = System.currentTimeMillis()
if (now - lastFrameSentAtMs < 350L) return
lastFrameSentAtMs = now
​val b64 = Base64.encodeToString(webpBytes, Base64.NO_WRAP)
val msg = JSONObject().put(
"realtimeInput",
JSONObject().put(
"mediaChunks",
JSONArray().put(JSONObject().apply {
put("mimeType", "image/webp")
put("data", b64)
})
)
)
webSocket?.send(msg.toString())
}
​fun streamAudioChunk(pcm: ShortArray, length: Int, vadState: Int) {
if (!connected.get()) {
ensureConnected()
return
}
if (vadState == AudioMicroChunk.VAD_SPEECH_START) {
turnCancelled.set(false)
parser.reset()
turnStartNs = SystemClock.elapsedRealtimeNanos()
firstTokenNs = 0L
activeUtterance = "(voice stream)"
maybeAttachVisualFrame()
}
​val byteBuf = ByteBuffer.allocate(length * 2).order(ByteOrder.LITTLE_ENDIAN)
for (i in 0 until length) {
byteBuf.putShort(pcm[i])
}
val b64 = Base64.encodeToString(byteBuf.array(), Base64.NO_WRAP)
val msg = JSONObject().put(
"realtimeInput",
JSONObject().put(
"mediaChunks",
JSONArray().put(JSONObject().apply {
put("mimeType", "audio/pcm;rate=16000")
put("data", b64)
})
)
)
webSocket?.send(msg.toString())
}
​fun sendTextTurn(utterance: String) {
if (!connected.get()) {
ensureConnected()
}
turnCancelled.set(false)
parser.reset()
activeUtterance = utterance
turnStartNs = SystemClock.elapsedRealtimeNanos()
firstTokenNs = 0L
​if (needsVisualFrame(utterance)) {
maybeAttachVisualFrame()
}
​val uiContext = UiMap.compactTextSnapshot()
val combined = if (uiContext.isNotEmpty()) {
"[UI_MAP]\n$uiContext\n[CMD]$utterance"
} else {
"[CMD] $utterance"
}
​val msg = JSONObject().put(
"clientContent",
JSONObject().apply {
put("turns", JSONArray().put(JSONObject().apply {
put("role", "user")
put("parts", JSONArray().put(JSONObject().put("text", combined)))
}))
put("turnComplete", true)
}
)
webSocket?.send(msg.toString())
}
​fun cancelCurrentTurn() {
turnCancelled.set(true)
parser.reset()
}
​private fun needsVisualFrame(text: String): Boolean {
val l = text.lowercase()
return l.contains("draw") || l.contains("cube") || l.contains("canvas") ||
l.contains("sketch") || l.contains("paint") || l.contains("pinch") || l.contains("crop")
}
​private fun maybeAttachVisualFrame() {
if (!prefs.webp512) return
VaniAccessibilityService.instance?.capture512WebpAsync { bytes ->
if (bytes != null) pushVisualFrameWebp(bytes)
}
}
​private fun handleServerJson(raw: String) {
if (turnCancelled.get()) return
try {
val root = JSONObject(raw)
val serverContent = root.optJSONObject("serverContent") ?: return
val modelTurn = serverContent.optJSONObject("modelTurn")
val parts = modelTurn?.optJSONArray("parts")
val nowNs = SystemClock.elapsedRealtimeNanos()
​if (parts != null) {
if (firstTokenNs == 0L && turnStartNs > 0L) {
firstTokenNs = nowNs
}
val chunkText = StringBuilder()
for (i in 0 until parts.length()) {
val t = parts.optJSONObject(i)?.optString("text").orEmpty()
if (t.isNotEmpty()) chunkText.append(t)
}
if (chunkText.isNotEmpty()) {
val text = chunkText.toString()
val cmds = parser.feedDelta(text)
if (cmds.isNotEmpty()) {
val rtt = lastRttMs.coerceAtLeast(40f)
val totalServerMs = if (turnStartNs > 0L) {
((nowNs - turnStartNs) / 1_000_000.0f).coerceAtLeast(rtt)
} else 200f
val tpuMs = (totalServerMs - rtt).coerceAtLeast(25f)
callback?.onPrimitivesBatch(activeUtterance, cmds, rtt, tpuMs)
} else if (!text.contains("(") && !prefs.silentExecuteFirst) {
callback?.onTextMessage(text.trim())
}
}
}
} catch (t: Throwable) {
Log.w(TAG, "Failed parsing Gemini 4 Live frame: ${t.message}")
}
}
​companion object {
private const val TAG = "VaniGeminiLive"
const val DEFAULT_MODEL = "gemini-4-live"
private const val SYSTEM_PROMPT =
"You are Vani in Silent Execute-First Mode (TEXT-only). " +
"Never add conversational filler. Emit ONLY compact batched primitives from this set: " +
"tap(id), tap_xy(x,y), type(id,"text",submitBool), draw_bezier([[x1,y1],[x2,y2],...]), " +
"multi_pinch([[[x1,y1],[x2,y2]],[[x3,y3],[x4,y4]]]), swipe(x1,y1,x2,y2,ms), global("back|home|recents"), control("cmd"). " +
"Use exact node IDs from [UI_MAP] whenever available."
}
}
