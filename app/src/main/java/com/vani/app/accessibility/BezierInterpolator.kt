package com.vani.app.accessibility
​import android.graphics.Path
import kotlin.math.max
import kotlin.math.roundToInt
​/
​Local 120Hz (8.33 ms/frame) curve interpolator converting sparse Bezier control
​points into dense frame-aligned screen coordinates and Android Paths.
*/
object BezierInterpolator {
​const val FRAME_MS_120HZ = 8.333333f
​fun sample120Hz(controlPoints: List<Pair<Float, Float>>, durationMs: Long): List<Pair<Float, Float>> {
if (controlPoints.size <= 1) return controlPoints
val steps = max(2, (durationMs / FRAME_MS_120HZ).roundToInt()).coerceAtMost(180)
val out = ArrayList<Pair<Float, Float>>(steps + 1)
​when (controlPoints.size) {
2 -> {
val (x0, y0) = controlPoints[0]
val (x1, y1) = controlPoints[1]
for (i in 0..steps) {
val t = i.toFloat() / steps
out.add((x0 + (x1 - x0) * t) to (y0 + (y1 - y0) * t))
}
}
3 -> {
val (x0, y0) = controlPoints[0]
val (x1, y1) = controlPoints[1]
val (x2, y2) = controlPoints[2]
for (i in 0..steps) {
val t = i.toFloat() / steps
val u = 1f - t
val x = u * u * x0 + 2f * u * t * x1 + t * t * x2
val y = u * u * y0 + 2f * u * t * y1 + t * t * y2
out.add(x to y)
}
}
else -> {
// De Casteljau evaluation across arbitrary polyline / higher-order control points
for (i in 0..steps) {
val t = i.toFloat() / steps
out.add(deCasteljau(controlPoints, t))
}
}
}
return out
}
​fun toPath(sampledPoints: List<Pair<Float, Float>>): Path {
val path = Path()
if (sampledPoints.isEmpty()) return path
path.moveTo(sampledPoints[0].first, sampledPoints[0].second)
for (i in 1 until sampledPoints.size) {
path.lineTo(sampledPoints[i].first, sampledPoints[i].second)
}
return path
}
​private fun deCasteljau(pts: List<Pair<Float, Float>>, t: Float): Pair<Float, Float> {
var cur = pts
val u = 1f - t
while (cur.size > 1) {
val next = ArrayList<Pair<Float, Float>>(cur.size - 1)
for (i in 0 until cur.size - 1) {
val x = u * cur[i].first + t * cur[i + 1].first
val y = u * cur[i].second + t * cur[i + 1].second
next.add(x to y)
}
cur = next
}
return cur[0]
}
}
