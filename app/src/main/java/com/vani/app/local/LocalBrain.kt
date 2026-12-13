package com.vani.app.local
​import android.os.SystemClock
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.audio.AudioMicroChunk
​data class LocalDispatchOutcome(
val ok: Boolean,
val usedTouch: Boolean
)
​data class LocalExecutionResult(
val executed: Boolean,
val utterance: String,
val actionLabel: String,
val inferMs: Float,
val routeMs: Float,
val dispatchBlock: (VaniAccessibilityService?) -> LocalDispatchOutcome
)
​class LocalBrain(
private val sherpa: SherpaEngine,
private val fastPaths: FastPaths,
private val intentMatcher: IntentMatcher
) {
@Volatile
private var lastPartialText = ""
​fun isSherpaReady(): Boolean = sherpa.isReady()
​fun resetStream() {
lastPartialText = ""
sherpa.resetStream()
}
​fun feedPcmChunk(
pcm: ShortArray,
length: Int,
vadState: Int,
speculativeEarlyFire: Boolean
): LocalExecutionResult? {
if (!sherpa.isReady()) return null
val partial = sherpa.acceptPcm16(pcm, length) ?: return null
val text = partial.text.trim()
if (text.isEmpty()) return null
​val shouldEvaluate = speculativeEarlyFire || partial.isEndpoint || vadState == AudioMicroChunk.VAD_SPEECH_END
if (!shouldEvaluate || (text == lastPartialText && !partial.isEndpoint)) {
return null
}
lastPartialText = text
​val matched = routeText(text, partial.inferMs)
if (matched != null && matched.executed) {
sherpa.resetStream()
lastPartialText = ""
}
return matched
}
​fun tryExecuteText(utterance: String): LocalExecutionResult? {
return routeText(utterance, inferMs = 0f)
}
​fun benchmarkRoute(sample: String): String {
val fast = fastPaths.match(sample)
return fast?.label ?: "no-match"
}
​private fun routeText(utterance: String, inferMs: Float): LocalExecutionResult? {
val t0 = SystemClock.elapsedRealtimeNanos()
​// 1. <0.1 ms FastPaths (instant system actions, app deep links, user controls)
val fastHit = fastPaths.match(utterance)
if (fastHit != null) {
val routeMs = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0f
return LocalExecutionResult(
executed = true,
utterance = utterance,
actionLabel = fastHit.label,
inferMs = inferMs,
routeMs = routeMs,
dispatchBlock = fastHit.executor
)
}
​// 2. <0.1 ms Offline UI IntentMatcher against live UiMap.kt SparseArray
val uiHit = intentMatcher.match(utterance)
if (uiHit != null) {
val routeMs = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0f
return LocalExecutionResult(
executed = true,
utterance = utterance,
actionLabel = uiHit.label,
inferMs = inferMs,
routeMs = routeMs,
dispatchBlock = uiHit.executor
)
}
​return null
}
}
