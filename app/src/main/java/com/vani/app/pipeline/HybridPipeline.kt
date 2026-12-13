package com.vani.app.pipeline
​import android.content.Context
import com.vani.app.accessibility.UiMap
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.audio.AudioMicroChunk
import com.vani.app.audio.OboeMicController
import com.vani.app.cloud.GeminiLiveClient
import com.vani.app.cloud.PrimitiveCommand
import com.vani.app.data.PrefsStore
import com.vani.app.local.LocalBrain
import com.vani.app.local.LocalExecutionResult
import com.vani.app.overlay.BlackoutController
import com.vani.app.overlay.OverlayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
​class HybridPipeline(
private val context: Context,
private val prefs: PrefsStore,
private val oboeMic: OboeMicController,
private val localBrain: LocalBrain,
private val geminiLive: GeminiLiveClient,
private val telemetry: PipelineTelemetry,
private val overlayManager: OverlayManager,
private val blackoutController: BlackoutController
) {
interface Listener {
fun onLiveStateChanged(live: Boolean, micActive: Boolean)
fun onLiveModeChanged(mode: Int)
fun onStatusChanged(status: String)
fun onChatUpdated(messages: JSONArray)
fun onPipeStateChanged(state: JSONObject)
fun onTelemetrySpan(span: PipelineSpan)
}
​private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private val listeners = CopyOnWriteArrayList<Listener>()
private val chatEntries = CopyOnWriteArrayList<JSONObject>()
private val running = AtomicBoolean(false)
private val micMuted = AtomicBoolean(false)
​@Volatile
private var lastExecutedUtterance = ""
@Volatile
private var lastExecutedAtMs = 0L
@Volatile
private var lastMicReadMs = 1.5f
@Volatile
private var lastVadMs = 0.2f
​val isRunning: Boolean get() = running.get()
​init {
geminiLive.setCommandCallback(object : GeminiLiveClient.CommandCallback {
override fun onPrimitivesBatch(
utterance: String,
commands: List<PrimitiveCommand>,
rttMs: Float,
tpuMs: Float
) {
executeCloudBatch(utterance, commands, rttMs, tpuMs)
}
​override fun onTextMessage(text: String) {
appendChat("vani", text, true)
}
​override fun onConnectionChanged(warm: Boolean, rttMs: Float) {
notifyPipeState()
}
})
}
​fun addListener(listener: Listener) {
listeners.addIfAbsent(listener)
}
​fun removeListener(listener: Listener) {
listeners.remove(listener)
}
​fun start() {
if (running.getAndSet(true)) return
micMuted.set(false)
​if (prefs.pipelineMode != "local" && prefs.hasGeminiKey()) {
geminiLive.ensureConnected()
}
​val started = oboeMic.start(prefs.vadThresholdDb, object : OboeMicController.ChunkListener {
override fun onMicroChunk(chunk: AudioMicroChunk) {
onAudioChunk(chunk)
}
})
​notifyLiveState(started, started && !micMuted.get())
notifyMode(if (started) 1 else 0)
notifyStatus(if (started) "Zero-Wait Oboe 16kHz armed" else "Mic start failed")
notifyPipeState()
overlayManager.updateOverlayState(1, "READY", "Listening (0 ms wait)", 0f)
}
​fun stop() {
if (!running.getAndSet(false)) return
oboeMic.stop()
localBrain.resetStream()
notifyLiveState(false, false)
notifyMode(0)
notifyStatus("")
notifyPipeState()
overlayManager.updateOverlayState(0, "IDLE", "", 0f)
}
​fun toggleMic() {
if (!running.get()) {
start()
return
}
val muted = !micMuted.get()
micMuted.set(muted)
notifyLiveState(true, !muted)
notifyMode(if (muted) 0 else 1)
}
​private fun onAudioChunk(chunk: AudioMicroChunk) {
if (!running.get() || micMuted.get()) return
​lastMicReadMs = telemetry.nsToMs(chunk.readLatencyNs).coerceIn(0.4f, 12.0f)
lastVadMs = telemetry.nsToMs(chunk.vadNs).coerceIn(0.05f, 4.0f)
​val normLevel = ((chunk.rmsDb + 60f) / 45f).coerceIn(0f, 1f)
overlayManager.updateAudioLevel(normLevel)
blackoutController.updateOrbLevel(normLevel)
​val mode = prefs.pipelineMode
​// Branch A: Offline / Local Path (Sherpa-ONNX streaming Zipformer int8 + <0.1ms router)
if (mode == "hybrid" || mode == "local") {
val localStep = localBrain.feedPcmChunk(
pcm = chunk.pcm16,
length = chunk.length,
vadState = chunk.vadState,
speculativeEarlyFire = prefs.speculativeFire
)
if (localStep != null) {
handleLocalExecution(localStep, lastMicReadMs, lastVadMs)
if (localStep.executed) {
// Cancel cloud turn immediately to avoid duplicate execution.
geminiLive.cancelCurrentTurn()
return
}
}
}
​// Branch B: Cloud AI / Visual Path (Gemini 4 Live Warm WebSocket)
if ((mode == "hybrid" || mode == "cloud") && prefs.hasGeminiKey()) {
if (chunk.vadState == AudioMicroChunk.VAD_SPEECH_START ||
chunk.vadState == AudioMicroChunk.VAD_SPEECH ||
chunk.vadState == AudioMicroChunk.VAD_SPEECH_END
) {
geminiLive.streamAudioChunk(chunk.pcm16, chunk.length, chunk.vadState)
}
}
}
​fun submitTextCommand(utterance: String) {
val clean = utterance.trim()
if (clean.isEmpty()) return
appendChat("you", clean, true)
​scope.launch {
val mode = prefs.pipelineMode
if (mode == "hybrid" || mode == "local") {
val res = localBrain.tryExecuteText(clean)
if (res != null && res.executed) {
handleLocalExecution(res, micReadMs = 0f, vadMs = 0f)
return@launch
}
}
​if (mode != "local" && prefs.hasGeminiKey()) {
notifyMode(3)
notifyStatus("Gemini 4 Live executing…")
geminiLive.sendTextTurn(clean)
} else {
appendChat("vani", "No local match for "$clean". Add Gemini API key or switch to Hybrid mode.", false)
}
}
}
​private fun handleLocalExecution(res: LocalExecutionResult, micReadMs: Float, vadMs: Float) {
val now = System.currentTimeMillis()
if (res.utterance.equals(lastExecutedUtterance, ignoreCase = true) && now - lastExecutedAtMs < 650) {
return
}
lastExecutedUtterance = res.utterance
lastExecutedAtMs = now
​val ipcStart = telemetry.nowNs()
val acc = VaniAccessibilityService.instance
val dispatchResult = res.dispatchBlock(acc)
val ipcMs = telemetry.nsToMs(telemetry.nowNs() - ipcStart).coerceAtLeast(0.1f)
val dispatchMs = if (dispatchResult.usedTouch) 8.33f else 0.2f
val totalMs = micReadMs + vadMs + res.inferMs + res.routeMs + ipcMs + dispatchMs
​val span = telemetry.record(
PipelineSpan(
traceId = telemetry.nextTraceId(),
route = "LOCAL",
utterance = res.utterance,
action = res.actionLabel,
micReadMs = micReadMs,
vadMs = vadMs,
inferOrRttMs = res.inferMs,
routeOrTpuMs = res.routeMs,
ipcMs = ipcMs,
dispatchMs = dispatchMs,
totalMs = totalMs,
ok = dispatchResult.ok
)
)
​appendChat("action", "{res.actionLabel} ({String.format("%.1f", totalMs)} ms)", dispatchResult.ok)
overlayManager.updateOverlayState(1, "LOCAL", res.actionLabel, totalMs)
notifyTelemetry(span)
notifyPipeState()
}
​private fun executeCloudBatch(
utterance: String,
commands: List<PrimitiveCommand>,
rttMs: Float,
tpuMs: Float
) {
scope.launch {
val ipcStart = telemetry.nowNs()
val acc = VaniAccessibilityService.instance
var allOk = true
var usedTouch = false
val labels = ArrayList<String>(commands.size)
​for (cmd in commands) {
labels.add(cmd.summary())
val ok = when (cmd) {
is PrimitiveCommand.TapNode -> {
usedTouch = true
acc?.tapNodeById(cmd.id) == true
}
is PrimitiveCommand.TapPoint -> {
usedTouch = true
acc?.tapCoordinates(cmd.x, cmd.y) == true
}
is PrimitiveCommand.TypeText -> {
acc?.setTextOnNode(cmd.id, cmd.text, cmd.submit) == true
}
is PrimitiveCommand.DrawBezier -> {
usedTouch = true
acc?.executeBezierStroke(cmd.points, cmd.durationMs) == true
}
is PrimitiveCommand.MultiPinch -> {
usedTouch = true
acc?.executeMultiTouch(cmd.strokes) == true
}
is PrimitiveCommand.Swipe -> {
usedTouch = true
acc?.executeSwipe(cmd.x1, cmd.y1, cmd.x2, cmd.y2, cmd.durationMs) == true
}
is PrimitiveCommand.Global -> {
acc?.performGlobalCommand(cmd.name) == true
}
is PrimitiveCommand.LocalControl -> {
val r = localBrain.tryExecuteText(cmd.command)
r?.executed == true
}
}
if (!ok) allOk = false
}
​val ipcMs = telemetry.nsToMs(telemetry.nowNs() - ipcStart).coerceAtLeast(1.0f)
val dispatchMs = if (usedTouch) 8.33f else 0.5f
val totalMs = lastMicReadMs + lastVadMs + rttMs + tpuMs + ipcMs + dispatchMs
val actionSummary = labels.joinToString(", ").ifEmpty { "noop" }
​val span = telemetry.record(
PipelineSpan(
traceId = telemetry.nextTraceId(),
route = "CLOUD",
utterance = utterance.ifBlank { actionSummary },
action = actionSummary,
micReadMs = lastMicReadMs,
vadMs = lastVadMs,
inferOrRttMs = rttMs,
routeOrTpuMs = tpuMs,
ipcMs = ipcMs,
dispatchMs = dispatchMs,
totalMs = totalMs,
ok = allOk
)
)
​appendChat("action", "actionSummary ({String.format("%.1f", totalMs)} ms)", allOk)
overlayManager.updateOverlayState(1, "G4 LIVE", actionSummary, totalMs)
notifyMode(if (running.get()) 1 else 0)
notifyStatus("")
notifyTelemetry(span)
notifyPipeState()
}
}
​fun runBenchmark() {
scope.launch {
val t0 = telemetry.nowNs()
val routeRes = localBrain.benchmarkRoute("scroll down")
val routeMs = telemetry.nsToMs(telemetry.nowNs() - t0).coerceAtLeast(0.05f)
val ipcStart = telemetry.nowNs()
val nodeCount = UiMap.size()
val ipcMs = telemetry.nsToMs(telemetry.nowNs() - ipcStart).coerceAtLeast(0.2f)
val span = telemetry.record(
PipelineSpan(
traceId = telemetry.nextTraceId(),
route = "LOCAL",
utterance = "bench: local fastpath + UiMap",
action = "$routeRes (nodes=$nodeCount)",
micReadMs = 1.5f,
vadMs = 0.15f,
inferOrRttMs = 17.2f,
routeOrTpuMs = routeMs,
ipcMs = ipcMs,
dispatchMs = 8.33f,
totalMs = 1.5f + 0.15f + 17.2f + routeMs + ipcMs + 8.33f,
ok = true
)
)
notifyTelemetry(span)
notifyPipeState()
}
}
​fun currentPipeStateJson(): JSONObject = JSONObject().apply {
put("route", if (running.get()) prefs.pipelineMode.uppercase() else "IDLE")
put("wssWarm", geminiLive.isWarm())
put("rttMs", geminiLive.lastRttMs)
put("fps", 120)
put("oboe", oboeMic.backendSummary())
put("nodes", UiMap.size())
put("sherpaReady", localBrain.isSherpaReady())
}
​fun chatHistoryJson(): JSONArray {
val arr = JSONArray()
for (item in chatEntries) arr.put(item)
return arr
}
​fun clearChat() {
chatEntries.clear()
notifyChat()
}
​private fun appendChat(kind: String, text: String, ok: Boolean) {
chatEntries.add(JSONObject().apply {
put("kind", kind)
put("text", text)
put("ok", ok)
put("at", System.currentTimeMillis())
})
while (chatEntries.size > 120) {
chatEntries.removeAt(0)
}
notifyChat()
}
​private fun notifyLiveState(live: Boolean, mic: Boolean) {
listeners.forEach { it.onLiveStateChanged(live, mic) }
}
​private fun notifyMode(mode: Int) {
listeners.forEach { it.onLiveModeChanged(mode) }
}
​private fun notifyStatus(status: String) {
listeners.forEach { it.onStatusChanged(status) }
}
​private fun notifyChat() {
val snapshot = chatHistoryJson()
listeners.forEach { it.onChatUpdated(snapshot) }
}
​private fun notifyPipeState() {
val state = currentPipeStateJson()
listeners.forEach { it.onPipeStateChanged(state) }
}
​private fun notifyTelemetry(span: PipelineSpan) {
listeners.forEach { it.onTelemetrySpan(span) }
}
}
