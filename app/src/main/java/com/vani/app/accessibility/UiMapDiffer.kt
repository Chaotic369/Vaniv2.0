package com.vani.app.accessibility
​class UiMapDiffer {
​private var lastSnapshot: Map<Int, String> = emptyMap()
​@Synchronized
fun computeDiff(current: Map<Int, String>): String {
if (lastSnapshot.isEmpty()) {
lastSnapshot = current
if (current.isEmpty()) return ""
return buildString {
append("[UI_MAP_FULL]\n")
current.values.take(80).forEach { append(it).append('\n') }
}.trimEnd()
}
​val addedOrChanged = ArrayList<String>()
val removedIds = ArrayList<Int>()
​for ((id, line) in current) {
if (lastSnapshot[id] != line) {
addedOrChanged.add("+$line")
}
}
for (id in lastSnapshot.keys) {
if (!current.containsKey(id)) {
removedIds.add(id)
}
}
​lastSnapshot = current
if (addedOrChanged.isEmpty() && removedIds.isEmpty()) return ""
​return buildString {
append("[UI_MAP_DIFF]\n")
for (line in addedOrChanged.take(48)) {
append(line).append('\n')
}
if (removedIds.isNotEmpty()) {
append("-").append(removedIds.joinToString(","))
}
}.trimEnd()
}
​@Synchronized
fun reset() {
lastSnapshot = emptyMap()
}
}
