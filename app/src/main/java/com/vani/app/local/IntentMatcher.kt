package com.vani.app.local
​import android.content.Context
import com.vani.app.accessibility.UiMap
​class IntentMatcher(
private val context: Context,
private val systemActions: SystemActions
) {
fun match(rawUtterance: String): MatchedAction? {
val text = rawUtterance.lowercase()
.replace(Regex("[^a-z0-9\s]"), " ")
.replace(Regex("\s+"), " ")
.trim()
.removePrefix("vani ")
.trim()
​if (text.isEmpty()) return null
​// Direct numeric node tap: "tap 12" / "click 5"
val idMatch = Regex("^(?:tap|click|press)\s+(\d+)$").find(text)
if (idMatch != null) {
val id = idMatch.groupValues[1].toIntOrNull() ?: return null
return MatchedAction("UiMap.tap($id)") { acc ->
val ok = acc?.tapNodeById(id) == true
LocalDispatchOutcome(ok = ok, usedTouch = true)
}
}
​// Label-based tap against live UiMap SparseArray: "tap export", "click search"
val tapLabelMatch = Regex("^(?:tap|click|press|hit|select)\s+(.+)").find(text)
if (tapLabelMatch != null) {
val query = tapLabelMatch.groupValues[1].trim()
val node = UiMap.findBestByLabel(query)
if (node != null) {
return MatchedAction("UiMap.tap({node.id}:"${node.label}")") { acc ->
val ok = acc?.tapNodeById(node.id) == true
LocalDispatchOutcome(ok = ok, usedTouch = true)
}
}
}
​// Offline typing into focused/editable node: "type hello world" / "search cat"
val typeMatch = Regex("^(?:type|write|enter|input)\s+(.+)").find(text)
if (typeMatch != null) {
val payload = typeMatch.groupValues[1].trim()
val editable = UiMap.findFocusedOrFirstEditable()
if (editable != null) {
return MatchedAction("UiMap.type({editable.id}, "$payload")") { acc ->
val ok = acc?.setTextOnNode(editable.id, payload, submit = false) == true
LocalDispatchOutcome(ok = ok, usedTouch = false)
}
}
}
​val searchMatch = Regex("^search\s+(?:for\s+)?(.+)").find(text)
if (searchMatch != null) {
val query = searchMatch.groupValues[1].trim()
val editable = UiMap.findFocusedOrFirstEditable()
if (editable != null) {
return MatchedAction("UiMap.search({editable.id}, "$query")") { acc ->
val ok = acc?.setTextOnNode(editable.id, query, submit = true) == true
LocalDispatchOutcome(ok = ok, usedTouch = false)
}
}
return MatchedAction("WebSearch("$query")") {
LocalDispatchOutcome(ok = systemActions.webSearch(query), usedTouch = false)
}
}
​return null
}
}
