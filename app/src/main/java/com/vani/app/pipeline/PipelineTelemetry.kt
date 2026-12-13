package com.vani.app.pipeline
​import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
​data class PipelineSpan(
val traceId: Long,
val route: String,
val utterance: String,
val action: String,
val micReadMs: Float,
val vadMs: Float,
val inferOrRttMs: Float,
val routeOrTpuMs: Float,
val ipcMs: Float,
val dispatchMs: Float,
val totalMs: Float,
val ok: Boolean,
val ts: Long = System.currentTimeMillis()
) {
fun toJson(): JSONObject = JSONObject().apply {
put("traceId", traceId)
put("route", route)
put("utterance", utterance)
put("action", action)
put("micReadMs", micReadMs)
put("vadMs", vadMs)
put("inferOrRttMs", inferOrRttMs)
put("routeOrTpuMs", routeOrTpuMs)
put("ipcMs", ipcMs)
put("dispatchMs", dispatchMs)
put("totalMs", totalMs)
put("ok", ok)
put("ts", ts)
}
}
​class PipelineTelemetry(private val capacity: Int = 200) {
​private val lock = Any()
private val ring = ArrayDeque<PipelineSpan>(capacity)
private var seq = 1L
​fun nextTraceId(): Long = synchronized(lock) { seq++ }
​fun nowNs(): Long = SystemClock.elapsedRealtimeNanos()
​fun nsToMs(deltaNs: Long): Float = (deltaNs.coerceAtLeast(0L) / 1_000_000.0).toFloat()
​fun record(span: PipelineSpan): PipelineSpan {
synchronized(lock) {
ring.addFirst(span)
while (ring.size > capacity) {
ring.removeLast()
}
}
return span
}
​fun clear() {
synchronized(lock) {
ring.clear()
}
}
​fun logsJson(): JSONArray {
val arr = JSONArray()
synchronized(lock) {
for (span in ring) {
arr.put(span.toJson())
}
}
return arr
}
}
