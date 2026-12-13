package com.vani.app.overlay
​import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
​/
​Hardware-accelerated 120Hz multi-cursor overlay supporting up to 10 simultaneous
​finger trails synchronized to Choreographer frame ticks.
*/
class MultiCursorView(context: Context) : View(context) {
​private data class CursorAnim(
val points: List<Pair<Float, Float>>,
val startMs: Long,
val durationMs: Long,
val fadeMs: Long
)
​private val lock = Any()
private val anims = ArrayList<CursorAnim>(10)
private var accentColor = Color.parseColor("#2563EB")
private var running = false
​private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
style = Paint.Style.STROKE
strokeWidth = 6f
strokeCap = Paint.Cap.ROUND
strokeJoin = Paint.Join.ROUND
}
private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
style = Paint.Style.FILL
}
private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
style = Paint.Style.FILL
}
private val scratchPath = Path()
​private val frameCallback = object : Choreographer.FrameCallback {
override fun doFrame(frameTimeNanos: Long) {
if (!running) return
invalidate()
val hasActive = synchronized(lock) {
val now = SystemClock.uptimeMillis()
anims.removeAll { now > it.startMs + it.durationMs + it.fadeMs }
anims.isNotEmpty()
}
if (hasActive) {
Choreographer.getInstance().postFrameCallback(this)
} else {
running = false
visibility = GONE
}
}
}
​init {
isClickable = false
isFocusable = false
visibility = GONE
}
​fun setAccentHex(hex: String) {
try {
accentColor = Color.parseColor(hex)
} catch (_: Exception) {
}
}
​fun showTap(x: Float, y: Float) {
showStrokes(listOf(listOf(x to y)), durationMs = 60L, fadeMs = 220L)
}
​fun showStrokes(strokes: List<List<Pair<Float, Float>>>, durationMs: Long, fadeMs: Long = 260L) {
val now = SystemClock.uptimeMillis()
synchronized(lock) {
anims.clear()
for (pts in strokes.take(10)) {
if (pts.isNotEmpty()) {
anims.add(CursorAnim(pts, now, durationMs.coerceAtLeast(16L), fadeMs))
}
}
}
post {
visibility = VISIBLE
if (!running) {
running = true
Choreographer.getInstance().postFrameCallback(frameCallback)
}
}
}
​override fun onDraw(canvas: Canvas) {
super.onDraw(canvas)
val now = SystemClock.uptimeMillis()
val snapshot = synchronized(lock) { anims.toList() }
if (snapshot.isEmpty()) return
​val r = Color.red(accentColor)
val g = Color.green(accentColor)
val b = Color.blue(accentColor)
​for (anim in snapshot) {
val elapsed = (now - anim.startMs).coerceAtLeast(0L)
val progress = (elapsed.toFloat() / anim.durationMs.toFloat()).coerceIn(0f, 1f)
val fadeAlpha = if (elapsed <= anim.durationMs) {
1f
} else {
1f - ((elapsed - anim.durationMs).toFloat() / anim.fadeMs.toFloat()).coerceIn(0f, 1f)
}
if (fadeAlpha <= 0.01f) continue
​val pts = anim.points
val maxIdx = ((pts.size - 1) * progress).toInt().coerceIn(0, pts.size - 1)
​if (pts.size >= 2 && maxIdx >= 1) {
scratchPath.reset()
scratchPath.moveTo(pts[0].first, pts[0].second)
for (i in 1..maxIdx) {
scratchPath.lineTo(pts[i].first, pts[i].second)
}
trailPaint.color = Color.argb((180 * fadeAlpha).toInt(), r, g, b)
canvas.drawPath(scratchPath, trailPaint)
}
​val head = pts[maxIdx]
haloPaint.color = Color.argb((70 * fadeAlpha).toInt(), r, g, b)
dotPaint.color = Color.argb((240 * fadeAlpha).toInt(), r, g, b)
canvas.drawCircle(head.first, head.second, 24f * (0.85f + 0.35f * (1f - fadeAlpha)), haloPaint)
canvas.drawCircle(head.first, head.second, 9f, dotPaint)
}
}
}
