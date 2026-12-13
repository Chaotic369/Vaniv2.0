package com.vani.app.local
​import android.content.Context
import android.content.Intent
import com.vani.app.accessibility.VaniAccessibilityService
import java.util.concurrent.ConcurrentHashMap
​data class MatchedAction(
val label: String,
val executor: (VaniAccessibilityService?) -> LocalDispatchOutcome
)
​class FastPaths(
private val context: Context,
private val registry: InstantControlsRegistry,
private val systemActions: SystemActions
) {
private val triggerMap = ConcurrentHashMap<String, String>()
private val appLabelToPkg = ConcurrentHashMap<String, String>()
​init {
rebuildIndex()
indexInstalledApps()
}
​fun rebuildIndex() {
triggerMap.clear()
for (item in registry.enabledControls()) {
val cmd = item.run.trim().lowercase()
if (cmd.isEmpty()) continue
triggerMap[normalize(item.name)] = cmd
triggerMap[normalize(cmd)] = cmd
for (phrase in item.say.split(",")) {
val p = normalize(phrase)
if (p.isNotEmpty()) triggerMap[p] = cmd
}
}
}
​fun indexInstalledApps() {
try {
val pm = context.packageManager
val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
val resolved = pm.queryIntentActivities(intent, 0)
appLabelToPkg.clear()
for (ri in resolved) {
val label = ri.loadLabel(pm)?.toString().orEmpty()
val pkg = ri.activityInfo?.packageName.orEmpty()
if (label.isNotEmpty() && pkg.isNotEmpty()) {
appLabelToPkg[normalize(label)] = pkg
}
}
} catch (_: Throwable) {
}
}
​fun match(rawUtterance: String): MatchedAction? {
val norm = normalize(rawUtterance)
if (norm.isEmpty()) return null
​// Exact O(1) lookup against enabled instant controls.
triggerMap[norm]?.let { cmd ->
return MatchedAction("FastPath($cmd)") { acc ->
systemActions.execute(cmd, acc)
}
}
​// Suffix O(1) check for natural prefix phrases like "vani scroll down".
val stripped = norm.removePrefix("vani ").removePrefix("hey vani ").trim()
if (stripped != norm) {
triggerMap[stripped]?.let { cmd ->
return MatchedAction("FastPath($cmd)") { acc ->
systemActions.execute(cmd, acc)
}
}
}
​// Direct app launch ("open <app>" / "launch <app>").
val openTarget = when {
stripped.startsWith("open ") -> stripped.removePrefix("open ").trim()
stripped.startsWith("launch ") -> stripped.removePrefix("launch ").trim()
else -> null
}
if (!openTarget.isNullOrEmpty()) {
// Check built-in category shortcuts first (open camera, open browser, etc.).
triggerMap["open $openTarget"]?.let { cmd ->
return MatchedAction("FastPath($cmd)") { acc ->
systemActions.execute(cmd, acc)
}
}
val pkg = appLabelToPkg[openTarget]
?: appLabelToPkg.entries.firstOrNull { it.key.startsWith(openTarget) }?.value
if (pkg != null) {
return MatchedAction("Launch($pkg)") {
LocalDispatchOutcome(ok = systemActions.launchPackage(pkg), usedTouch = false)
}
}
}
​// Blackout focus mode quick trigger.
if (stripped == "blackout" || stripped == "blackout mode" || stripped == "start blackout focus mode") {
return MatchedAction("Blackout.show()") {
LocalDispatchOutcome(ok = systemActions.openBlackout(), usedTouch = false)
}
}
​return null
}
​private fun normalize(s: String): String {
return s.lowercase()
.replace(Regex("[^a-z0-9\s]"), " ")
.replace(Regex("\s+"), " ")
.trim()
}
}
