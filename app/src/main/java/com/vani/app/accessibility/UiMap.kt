package com.vani.app.accessibility
​import android.graphics.Rect
import android.util.SparseArray
import android.view.accessibility.AccessibilityNodeInfo
​data class UiNode(
val id: Int,
val label: String,
val viewId: String,
val className: String,
val bounds: Rect,
val clickable: Boolean,
val editable: Boolean,
val scrollable: Boolean,
val focused: Boolean
) {
fun compactLine(): String {
val flags = buildString {
if (clickable) append('C')
if (editable) append('E')
if (scrollable) append('S')
if (focused) append('F')
}
return "id|{label.take(36)}\vert{}flags|[{bounds.left},{bounds.top},{bounds.right},${bounds.bottom}]"
}
}
​/
​Zero-boxing SparseArray node index for 100% accurate O(1)/O(log n) node ID taps.
*/
object UiMap {
​private val lock = Any()
private val map = SparseArray<UiNode>(128)
private val rawNodes = SparseArray<AccessibilityNodeInfo>(128)
​fun size(): Int = synchronized(lock) { map.size() }
​fun get(id: Int): UiNode? = synchronized(lock) { map.get(id) }
​fun getNodeInfo(id: Int): AccessibilityNodeInfo? = synchronized(lock) { rawNodes.get(id) }
​fun rebuildFromRoot(root: AccessibilityNodeInfo?): List<UiNode> {
val list = ArrayList<UiNode>(96)
if (root == null) {
clear()
return list
}
​val nextMap = SparseArray<UiNode>(96)
val nextRaw = SparseArray<AccessibilityNodeInfo>(96)
var nextId = 1
​fun walk(node: AccessibilityNodeInfo?, depth: Int) {
if (node == null || depth > 24 || nextId > 160) return
if (!node.isVisibleToUser) return
​val text = node.text?.toString()?.trim().orEmpty()
val desc = node.contentDescription?.toString()?.trim().orEmpty()
val label = when {
text.isNotEmpty() -> text
desc.isNotEmpty() -> desc
else -> node.viewIdResourceName?.substringAfterLast('/')?.trim().orEmpty()
}
​val interactive = node.isClickable || node.isEditable || node.isScrollable || node.isCheckable
if (interactive || label.isNotEmpty()) {
val bounds = Rect()
node.getBoundsInScreen(bounds)
if (bounds.width() > 2 && bounds.height() > 2) {
val id = nextId++
val uiNode = UiNode(
id = id,
label = label,
viewId = node.viewIdResourceName.orEmpty(),
className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
bounds = bounds,
clickable = node.isClickable,
editable = node.isEditable,
scrollable = node.isScrollable,
focused = node.isFocused
)
nextMap.put(id, uiNode)
nextRaw.put(id, node)
list.add(uiNode)
}
}
​val count = node.childCount
for (i in 0 until count) {
walk(node.getChild(i), depth + 1)
}
}
​walk(root, 0)
​synchronized(lock) {
map.clear()
rawNodes.clear()
for (i in 0 until nextMap.size()) {
val k = nextMap.keyAt(i)
map.put(k, nextMap.valueAt(i))
rawNodes.put(k, nextRaw.valueAt(i))
}
}
return list
}
​fun findBestByLabel(query: String): UiNode? {
val q = query.trim().lowercase()
if (q.isEmpty()) return null
synchronized(lock) {
var containsHit: UiNode? = null
for (i in 0 until map.size()) {
val n = map.valueAt(i)
val lbl = n.label.lowercase()
if (lbl == q) return n
if (containsHit == null && lbl.contains(q)) {
containsHit = n
}
}
return containsHit
}
}
​fun findFocusedOrFirstEditable(): UiNode? = synchronized(lock) {
var firstEditable: UiNode? = null
for (i in 0 until map.size()) {
val n = map.valueAt(i)
if (n.editable) {
if (n.focused) return n
if (firstEditable == null) firstEditable = n
}
}
return firstEditable
}
​fun findFirstScrollable(): UiNode? = synchronized(lock) {
for (i in 0 until map.size()) {
val n = map.valueAt(i)
if (n.scrollable) return n
}
return null
}
​fun snapshotLines(): Map<Int, String> = synchronized(lock) {
val out = LinkedHashMap<Int, String>(map.size())
for (i in 0 until map.size()) {
val n = map.valueAt(i)
out[n.id] = n.compactLine()
}
out
}
​fun compactTextSnapshot(limit: Int = 80): String = synchronized(lock) {
val sb = StringBuilder()
val count = minOf(map.size(), limit)
for (i in 0 until count) {
if (i > 0) sb.append('\n')
sb.append(map.valueAt(i).compactLine())
}
sb.toString()
}
​fun clear() = synchronized(lock) {
map.clear()
rawNodes.clear()
}
}
