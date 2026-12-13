package com.vani.app.accessibility
​import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import com.vani.app.VaniApp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
​/
​120Hz (~8.33 ms) Choreographer frame-aligned GestureDescription injector.
​Supports up to 10 simultaneous multi-finger strokes and local Bezier interpolation.
*/
class GestureExecutor120Hz(private val service: AccessibilityService) {
​private val mainHandler = Handler(Looper.getMainLooper())
​fun tap(x: Float, y: Float, durationMs: Long = 16L): Boolean {
val clampedX = x.coerceAtLeast(1f)
val clampedY = y.coerceAtLeast(1f)
val path = Path().apply { moveTo(clampedX, clampedY) }
val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(8L))
val gesture = GestureDescription.Builder().addStroke(stroke).build()
if (VaniApp.instance.prefs.multiCursorOverlay) {
VaniApp.instance.overlayManager.showTapCursor(clampedX, clampedY)
}
return dispatchFrameAligned(gesture)
}
​fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 160L): Boolean {
val pts = listOf(x1 to y1, x2 to y2)
return bezierStroke(pts, durationMs)
}
​fun bezierStroke(controlPoints: List<Pair<Float, Float>>, durationMs: Long = 280L): Boolean {
if (controlPoints.size < 2) return false
val safeDur = durationMs.coerceIn(16L, 2500L)
val useBezier = VaniApp.instance.prefs.localBezier
val sampled = if (useBezier) {
BezierInterpolator.sample120Hz(controlPoints, safeDur)
} else {
controlPoints
}
val path = BezierInterpolator.toPath(sampled)
val stroke = GestureDescription.StrokeDescription(path, 0L, safeDur)
val gesture = GestureDescription.Builder().addStroke(stroke).build()
​if (VaniApp.instance.prefs.multiCursorOverlay) {
VaniApp.instance.overlayManager.showMultiCursors(listOf(sampled), safeDur)
}
return dispatchFrameAligned(gesture)
}
​fun multiTouch(strokes: List<List<Pair<Float, Float>>>, durationMs: Long = 260L): Boolean {
if (strokes.isEmpty()) return false
val safeDur = durationMs.coerceIn(24L, 2500L)
val limited = strokes.take(MAX_SIMULTANEOUS_CURSORS)
val useBezier = VaniApp.instance.prefs.localBezier
​val builder = GestureDescription.Builder()
val sampledList = ArrayList<List<Pair<Float, Float>>>(limited.size)
​for (rawPts in limited) {
if (rawPts.size < 2) continue
val sampled = if (useBezier) {
BezierInterpolator.sample120Hz(rawPts, safeDur)
} else {
rawPts
}
sampledList.add(sampled)
val path = BezierInterpolator.toPath(sampled)
builder.addStroke(GestureDescription.StrokeDescription(path, 0L, safeDur))
}
if (sampledList.isEmpty()) return false
​if (VaniApp.instance.prefs.multiCursorOverlay) {
VaniApp.instance.overlayManager.showMultiCursors(sampledList, safeDur)
}
return dispatchFrameAligned(builder.build())
}
​private fun dispatchFrameAligned(gesture: GestureDescription): Boolean {
val latch = CountDownLatch(1)
val accepted = AtomicBoolean(false)
val align120Hz = VaniApp.instance.prefs.dispatch120Hz
​val fireNow = {
try {
val ok = service.dispatchGesture(gesture, null, null)
accepted.set(ok)
} catch (_: Throwable) {
accepted.set(false)
} finally {
latch.countDown()
}
}
​mainHandler.post {
if (align120Hz) {
Choreographer.getInstance().postFrameCallback {
fireNow()
}
} else {
fireNow()
}
}
​latch.await(120L, TimeUnit.MILLISECONDS)
return accepted.get()
}
​companion object {
const val MAX_SIMULTANEOUS_CURSORS = 10
}
}
