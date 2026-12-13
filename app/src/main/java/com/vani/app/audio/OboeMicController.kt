package com.vani.app.audio
​import android.os.Process
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
​data class AudioMicroChunk(
val pcm16: ShortArray,
val length: Int,
val captureNs: Long,
val readLatencyNs: Long,
val vadNs: Long,
val vadState: Int,
val rmsDb: Float
) {
companion object {
const val VAD_SILENCE = 0
const val VAD_SPEECH_START = 1
const val VAD_SPEECH = 2
const val VAD_SPEECH_END = 3
}
}
​class OboeMicController {
​interface ChunkListener {
fun onMicroChunk(chunk: AudioMicroChunk)
}
​private val running = AtomicBoolean(false)
private var readerThread: Thread? = null
@Volatile
private var listener: ChunkListener? = null
@Volatile
private var vadThresholdDb: Float = -36f
​private val directPcmBuffer: ByteBuffer =
ByteBuffer.allocateDirect(MAX_DRAIN_SAMPLES * 2).order(ByteOrder.nativeOrder())
private val metaLongs = LongArray(4)
private val metaFloats = FloatArray(1)
​fun start(thresholdDb: Float, listener: ChunkListener): Boolean {
this.listener = listener
this.vadThresholdDb = thresholdDb
if (running.get()) return true
​val ok = try {
nativeStart(thresholdDb, DEFAULT_HANGOVER_FRAMES)
} catch (_: UnsatisfiedLinkError) {
false
}
if (!ok) return false
​running.set(true)
readerThread = thread(start = true, name = "VaniOboeDrain") {
Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
val shortView = directPcmBuffer.asShortBuffer()
while (running.get()) {
val count = nativeDrainDirect(directPcmBuffer, MAX_DRAIN_SAMPLES, metaLongs, metaFloats)
if (count > 0) {
val pcm = ShortArray(count)
shortView.position(0)
shortView.get(pcm, 0, count)
val chunk = AudioMicroChunk(
pcm16 = pcm,
length = count,
captureNs = metaLongs[0],
readLatencyNs = metaLongs[1],
vadNs = metaLongs[2],
vadState = metaLongs[3].toInt(),
rmsDb = metaFloats[0]
)
this.listener?.onMicroChunk(chunk)
} else {
try {
Thread.sleep(3)
} catch (_: InterruptedException) {
break
}
}
}
}
return true
}
​fun stop() {
running.set(false)
readerThread?.interrupt()
readerThread = null
try {
nativeStop()
} catch (_: UnsatisfiedLinkError) {
}
}
​fun setVadThreshold(thresholdDb: Float) {
vadThresholdDb = thresholdDb
try {
nativeSetVad(thresholdDb, DEFAULT_HANGOVER_FRAMES)
} catch (_: UnsatisfiedLinkError) {
}
}
​fun isRunning(): Boolean = running.get()
​fun backendSummary(): String {
return try {
val api = when (nativeAudioApi()) {
2 -> "AAudio"
1 -> "OpenSLES"
else -> "Oboe"
}
val mode = if (nativeIsExclusive()) "Exclusive" else "Shared"
"apimode"
} catch (_: UnsatisfiedLinkError) {
"Oboe NDK"
}
}
​private external fun nativeStart(vadThresholdDb: Float, hangoverFrames: Int): Boolean
private external fun nativeStop()
private external fun nativeSetVad(vadThresholdDb: Float, hangoverFrames: Int)
private external fun nativeDrainDirect(
directPcmBuffer: ByteBuffer,
maxSamples: Int,
outMetaLongs: LongArray,
outMetaFloats: FloatArray
): Int
private external fun nativeAudioApi(): Int
private external fun nativeIsExclusive(): Boolean
private external fun nativeFramesPerBurst(): Int
​companion object {
const val SAMPLE_RATE = 16000
const val MAX_DRAIN_SAMPLES = 320 // 20 ms max per drain
const val DEFAULT_HANGOVER_FRAMES = 14
​init {
try {
System.loadLibrary("vani_audio")
} catch (_: UnsatisfiedLinkError) {
}
}
}
}
