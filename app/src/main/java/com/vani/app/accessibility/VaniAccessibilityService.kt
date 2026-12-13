package com.vani.app.accessibility
​import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.vani.app.VaniApp
import com.vani.app.cloud.ScreenFrameEncoder
import java.util.concurrent.Executors
​class VaniAccessibilityService : AccessibilityService() {
​private lateinit var gestureExecutor: GestureExecutor120Hz
private val mapDiffer = UiMapDiffer()
private val bgExecutor = Executors.newSingleThreadExecutor()
​@Volatile
private var lastMapRebuildAtMs = 0L
@Volatile
private var lastVolDownAtMs = 0L
​override fun onServiceConnected() {
super.onServiceConnected()
instance = this
gestureExecutor = GestureExecutor120Hz(this)
rebuildAndDiffUiMap(force = true)
}
​override fun onAccessibilityEvent(event: AccessibilityEvent?) {
val now = System.currentTimeMillis()
if (now - lastMapRebuildAtMs < 60L) return
lastMapRebuildAtMs = now
rebuildAndDiffUiMap(force = false)
}
​override fun onInterrupt() {
}
​override fun onDestroy() {
if (instance === this) {
instance = null
}
UiMap.clear()
mapDiffer.reset()
super.onDestroy()
}
​override fun onKeyEvent(event: KeyEvent?): Boolean {
if (event != null && event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
val app = VaniApp.instance
if (app.prefs.volumeDoubleDown) {
val now = System.currentTimeMillis()
if (now - lastVolDownAtMs in 50L..380L) {
lastVolDownAtMs = 0L
if (app.pipeline.isRunning) {
app.pipeline.stop()
} else {
app.pipeline.start()
}
return true
}
lastVolDownAtMs = now
}
}
return super.onKeyEvent(event)
}
​private fun rebuildAndDiffUiMap(force: Boolean) {
val root = rootInActiveWindow ?: return
UiMap.rebuildFromRoot(root)
val app = VaniApp.instance
if (force || (app.prefs.diffUiMap && app.geminiLive.isWarm())) {
val diff = mapDiffer.computeDiff(UiMap.snapshotLines())
if (diff.isNotEmpty() && app.geminiLive.isWarm()) {
app.geminiLive.pushUiMapDiff(diff)
}
}
}
​fun tapNodeById(id: Int): Boolean {
val node = UiMap.getNodeInfo(id)
if (node != null) {
try {
if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
return true
}
} catch (_: Throwable) {
}
}
val uiNode = UiMap.get(id) ?: return false
return gestureExecutor.tap(
uiNode.bounds.exactCenterX(),
uiNode.bounds.exactCenterY(),
durationMs = 10L
)
}
​fun tapCoordinates(x: Float, y: Float): Boolean {
return gestureExecutor.tap(x, y, durationMs = 10L)
}
​fun tapFirstMatchingText(candidates: List<String>): Boolean {
for (c in candidates) {
val hit = UiMap.findBestByLabel(c)
if (hit != null) return tapNodeById(hit.id)
}
return false
}
​fun setTextOnNode(id: Int, text: String, submit: Boolean): Boolean {
val node = UiMap.getNodeInfo(id) ?: return false
return try {
node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
val args = Bundle().apply {
putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
}
val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
if (submit && Build.VERSION.SDK_INT >= 30) {
node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
}
ok
} catch (_: Throwable) {
false
}
}
​fun executeBezierStroke(points: List<Pair<Float, Float>>, durationMs: Long): Boolean {
return gestureExecutor.bezierStroke(points, durationMs)
}
​fun executeMultiTouch(strokes: List<List<Pair<Float, Float>>>): Boolean {
return gestureExecutor.multiTouch(strokes)
}
​fun executeSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
return gestureExecutor.swipe(x1, y1, x2, y2, durationMs)
}
​fun performGlobalCommand(name: String): Boolean {
val action = when (name.trim().lowercase()) {
"home" -> GLOBAL_ACTION_HOME
"back" -> GLOBAL_ACTION_BACK
"recents" -> GLOBAL_ACTION_RECENTS
"notifications" -> GLOBAL_ACTION_NOTIFICATIONS
"quick settings" -> GLOBAL_ACTION_QUICK_SETTINGS
"power menu" -> GLOBAL_ACTION_POWER_DIALOG
"split screen" -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
"screenshot" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT else return false
"lock screen" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else return false
else -> return false
}
return performGlobalAction(action)
}
​fun performScroll(cmd: String): Boolean {
val dm = screenMetrics()
val cx = dm.widthPixels * 0.5f
val cy = dm.heightPixels * 0.5f
val dy = dm.heightPixels * 0.28f
val dx = dm.widthPixels * 0.32f
return when (cmd) {
"scroll down" -> gestureExecutor.swipe(cx, cy + dy, cx, cy - dy, 140L)
"scroll up" -> gestureExecutor.swipe(cx, cy - dy, cx, cy + dy, 140L)
"scroll left" -> gestureExecutor.swipe(cx - dx, cy, cx + dx, cy, 140L)
"scroll right" -> gestureExecutor.swipe(cx + dx, cy, cx - dx, cy, 140L)
"scroll to top" -> gestureExecutor.swipe(cx, dm.heightPixels * 0.22f, cx, dm.heightPixels * 0.85f, 110L)
"scroll to bottom" -> gestureExecutor.swipe(cx, dm.heightPixels * 0.85f, cx, dm.heightPixels * 0.22f, 110L)
else -> false
}
}
​fun performSwipeDirection(dir: String): Boolean {
val dm = screenMetrics()
val cx = dm.widthPixels * 0.5f
val cy = dm.heightPixels * 0.5f
val dy = dm.heightPixels * 0.30f
val dx = dm.widthPixels * 0.35f
return when (dir.lowercase()) {
"left" -> gestureExecutor.swipe(cx + dx, cy, cx - dx, cy, 130L)
"right" -> gestureExecutor.swipe(cx - dx, cy, cx + dx, cy, 130L)
"up" -> gestureExecutor.swipe(cx, cy + dy, cx, cy - dy, 130L)
"down" -> gestureExecutor.swipe(cx, cy - dy, cx, cy + dy, 130L)
else -> false
}
}
​fun performZoom(zoomIn: Boolean): Boolean {
val dm = screenMetrics()
val cx = dm.widthPixels * 0.5f
val cy = dm.heightPixels * 0.5f
val inner = dm.widthPixels * 0.10f
val outer = dm.widthPixels * 0.32f
val strokes = if (zoomIn) {
listOf(
listOf((cx - inner) to cy, (cx - outer) to cy),
listOf((cx + inner) to cy, (cx + outer) to cy)
)
} else {
listOf(
listOf((cx - outer) to cy, (cx - inner) to cy),
listOf((cx + outer) to cy, (cx + inner) to cy)
)
}
return gestureExecutor.multiTouch(strokes, 180L)
}
​fun performEditAction(action: String): Boolean {
val focused = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
?: UiMap.findFocusedOrFirstEditable()?.let { UiMap.getNodeInfo(it.id) }
?: return false
return try {
when (action) {
"copy" -> focused.performAction(AccessibilityNodeInfo.ACTION_COPY)
"cut" -> focused.performAction(AccessibilityNodeInfo.ACTION_CUT)
"paste" -> focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
"select_all" -> {
val len = focused.text?.length ?: 0
val b = Bundle().apply {
putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len)
}
focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, b)
}
"enter" -> {
if (Build.VERSION.SDK_INT >= 30) {
focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
} else false
}
else -> false
}
} catch (_: Throwable) {
false
}
}
​fun capture512WebpAsync(callback: (ByteArray?) -> Unit) {
if (Build.VERSION.SDK_INT < 30) {
callback(null)
return
}
try {
takeScreenshot(
Display.DEFAULT_DISPLAY,
bgExecutor,
object : TakeScreenshotCallback {
override fun onSuccess(screenshot: ScreenshotResult) {
try {
val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
screenshot.hardwareBuffer.close()
if (hw == null) {
callback(null)
return
}
val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
hw.recycle()
val bytes = ScreenFrameEncoder.encode512Webp(soft)
soft.recycle()
callback(bytes)
} catch (_: Throwable) {
callback(null)
}
}
​override fun onFailure(errorCode: Int) {
callback(null)
}
}
)
} catch (_: Throwable) {
callback(null)
}
}
​private fun screenMetrics(): DisplayMetrics = resources.displayMetrics
​companion object {
@Volatile
var instance: VaniAccessibilityService? = null
private set
}
}
