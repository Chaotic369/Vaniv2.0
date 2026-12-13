package com.vani.app.cloud
​sealed class PrimitiveCommand {
abstract fun summary(): String
​data class TapNode(val id: Int) : PrimitiveCommand() {
override fun summary() = "tap($id)"
}
​data class TapPoint(val x: Float, val y: Float) : PrimitiveCommand() {
override fun summary() = "tap_xy({x.toInt()},{y.toInt()})"
}
​data class TypeText(val id: Int, val text: String, val submit: Boolean = false) : PrimitiveCommand() {
override fun summary() = "type(id,\"{text.take(24)}")"
}
​data class DrawBezier(val points: List<Pair<Float, Float>>, val durationMs: Long = 320L) : PrimitiveCommand() {
override fun summary() = "draw_bezier(${points.size}pts)"
}
​data class MultiPinch(val strokes: List<List<Pair<Float, Float>>>) : PrimitiveCommand() {
override fun summary() = "multi_pinch(${strokes.size}f)"
}
​data class Swipe(
val x1: Float,
val y1: Float,
val x2: Float,
val y2: Float,
val durationMs: Long = 180L
) : PrimitiveCommand() {
override fun summary() = "swipe({x1.toInt()},{y1.toInt()}->{x2.toInt()},{y2.toInt()})"
}
​data class Global(val name: String) : PrimitiveCommand() {
override fun summary() = "global($name)"
}
​data class LocalControl(val command: String) : PrimitiveCommand() {
override fun summary() = "control($command)"
}
}
​/
​Streaming zero-wait parser for Gemini 4 Live Silent Execute-First primitive emissions.
​Parses batched primitives such as:
​tap(14)
​type(14, "cat", true)
​draw_bezier([[120,400],[320,280],[520,400]])
​multi_pinch([[[300,600],[200,500]],[[500,600],[600,700]]])
​swipe(540, 1600, 540, 600, 160)
*/
class PrimitiveParser {
​private val buffer = StringBuilder()
​fun reset() {
buffer.setLength(0)
}
​fun feedDelta(delta: String): List<PrimitiveCommand> {
buffer.append(delta)
return extractCompletedCalls()
}
​fun flushAll(fullText: String): List<PrimitiveCommand> {
buffer.clear()
buffer.append(fullText)
return extractCompletedCalls()
}
​private fun extractCompletedCalls(): List<PrimitiveCommand> {
val out = mutableListOf<PrimitiveCommand>()
var cursor = 0
val src = buffer.toString()
​while (cursor < src.length) {
val match = CALL_START_REGEX.find(src, cursor) ?: break
val name = match.groupValues[1].lowercase()
val openParen = match.range.last
val closeParen = findMatchingParen(src, openParen)
if (closeParen < 0) {
// Incomplete primitive call still streaming over WebSocket; wait for next delta.
break
}
val argsStr = src.substring(openParen + 1, closeParen).trim()
parseSingle(name, argsStr)?.let { out.add(it) }
cursor = closeParen + 1
}
​if (cursor > 0) {
buffer.delete(0, cursor)
}
return out
}
​private fun findMatchingParen(s: String, openIdx: Int): Int {
var depth = 0
var inStr = false
var quoteChar = '"'
var escaped = false
for (i in openIdx until s.length) {
val c = s[i]
if (inStr) {
if (escaped) {
escaped = false
} else if (c == '\') {
escaped = true
} else if (c == quoteChar) {
inStr = false
}
} else {
when (c) {
'"', ''' -> {
inStr = true
quoteChar = c
}
'(' -> depth++
')' -> {
depth--
if (depth == 0) return i
}
}
}
}
return -1
}
​private fun parseSingle(name: String, args: String): PrimitiveCommand? {
return when (name) {
"tap" -> {
val id = args.trim().toIntOrNull() ?: return null
PrimitiveCommand.TapNode(id)
}
"tap_xy" -> {
val nums = extractFloats(args)
if (nums.size >= 2) PrimitiveCommand.TapPoint(nums[0], nums[1]) else null
}
"type" -> parseTypeCommand(args)
"draw_bezier" -> {
val pts = parsePointList(args)
if (pts.size >= 2) PrimitiveCommand.DrawBezier(pts) else null
}
"multi_pinch" -> {
val strokes = parseStrokeList(args)
if (strokes.isNotEmpty()) PrimitiveCommand.MultiPinch(strokes) else null
}
"swipe" -> {
val nums = extractFloats(args)
if (nums.size >= 4) {
val dur = if (nums.size >= 5) nums[4].toLong().coerceIn(40L, 1200L) else 180L
PrimitiveCommand.Swipe(nums[0], nums[1], nums[2], nums[3], dur)
} else null
}
"global" -> {
val clean = args.trim().trim('"', ''')
if (clean.isNotEmpty()) PrimitiveCommand.Global(clean) else null
}
"control" -> {
val clean = args.trim().trim('"', ''')
if (clean.isNotEmpty()) PrimitiveCommand.LocalControl(clean) else null
}
else -> null
}
}
​private fun parseTypeCommand(args: String): PrimitiveCommand.TypeText? {
val firstComma = args.indexOf(',')
if (firstComma < 0) return null
val id = args.substring(0, firstComma).trim().toIntOrNull() ?: return null
val rest = args.substring(firstComma + 1).trim()
val m = Regex("""^"'"'?""").find(rest) ?: return null
val text = m.groupValues[1].replace("\"", """).replace("\'", "'")
val submit = m.groupValues.getOrNull(2)?.equals("true", ignoreCase = true) == true
return PrimitiveCommand.TypeText(id, text, submit)
}
​private fun parsePointList(args: String): List<Pair<Float, Float>> {
val pts = mutableListOf<Pair<Float, Float>>()
for (m in PAIR_REGEX.findAll(args)) {
val x = m.groupValues[1].toFloatOrNull() ?: continue
val y = m.groupValues[2].toFloatOrNull() ?: continue
pts.add(x to y)
}
return pts
}
​private fun parseStrokeList(args: String): List<List<Pair<Float, Float>>> {
val strokes = mutableListOf<List<Pair<Float, Float>>>()
val strokeRegex = Regex("""[\s*(?:[\s*-?\d+(?:.\d+)?\s*,\s*-?\d+(?:.\d+)?\s*]\s*,?\s*){2,}]""")
for (m in strokeRegex.findAll(args)) {
val pts = parsePointList(m.value)
if (pts.size >= 2) strokes.add(pts)
}
if (strokes.isEmpty()) {
// Fallback: 4 floats -> two symmetric pinch strokes around center.
val nums = extractFloats(args)
if (nums.size >= 4) {
val cx = nums[0]
val cy = nums[1]
val rStart = nums[2]
val rEnd = nums[3]
strokes.add(listOf((cx - rStart) to cy, (cx - rEnd) to cy))
strokes.add(listOf((cx + rStart) to cy, (cx + rEnd) to cy))
}
}
return strokes.take(10)
}
​private fun extractFloats(s: String): List<Float> =
FLOAT_REGEX.findAll(s).mapNotNull { it.value.toFloatOrNull() }.toList()
​companion object {
private val CALL_START_REGEX = Regex("""\b(tap_xy|tap|type|draw_bezier|multi_pinch|swipe|global|control)\s*(""")
private val PAIR_REGEX = Regex("""[\s*(-?\d+(?:.\d+)?)\s*,\s*(-?\d+(?:.\d+)?)\s*]""")
private val FLOAT_REGEX = Regex("""-?\d+(?:.\d+)?""")
}
}
