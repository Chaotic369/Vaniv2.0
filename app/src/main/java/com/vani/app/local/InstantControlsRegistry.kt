package com.vani.app.local
​import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
​data class InstantControl(
val name: String,
val say: String,
val run: String,
val on: Boolean
)
​class InstantControlsRegistry(context: Context) {
​private val prefs = context.getSharedPreferences("vani_instant_controls", Context.MODE_PRIVATE)
private var controls: MutableList<InstantControl> = mutableListOf()
var appsEnabled: Boolean = true
var chainEnabled: Boolean = true
​init {
load()
}
​@Synchronized
fun enabledControls(): List<InstantControl> = controls.filter { it.on }
​@Synchronized
fun toJson(): JSONObject = JSONObject().apply {
put("apps", appsEnabled)
put("chain", chainEnabled)
put("list", JSONArray().apply {
for (c in controls) {
put(JSONObject().apply {
put("name", c.name)
put("say", c.say)
put("run", c.run)
put("on", c.on)
put("ok", true)
})
}
})
}
​@Synchronized
fun updateFromJson(obj: JSONObject) {
if (obj.has("apps")) appsEnabled = obj.optBoolean("apps", true)
if (obj.has("chain")) chainEnabled = obj.optBoolean("chain", true)
val arr = obj.optJSONArray("list")
if (arr != null) {
val next = mutableListOf<InstantControl>()
for (i in 0 until arr.length()) {
val it = arr.optJSONObject(i) ?: continue
val run = it.optString("run").trim().lowercase()
if (run.isEmpty()) continue
val name = it.optString("name").ifBlank { run }
val say = it.optString("say").ifBlank { run }
next.add(InstantControl(name = name, say = say, run = run, on = it.optBoolean("on", true)))
}
controls = next
}
save()
}
​@Synchronized
fun resetDefaults() {
controls = defaultControls().toMutableList()
appsEnabled = true
chainEnabled = true
save()
}
​private fun load() {
val raw = prefs.getString("json", null)
if (raw.isNullOrBlank()) {
controls = defaultControls().toMutableList()
save()
return
}
try {
updateFromJson(JSONObject(raw))
} catch (_: Exception) {
controls = defaultControls().toMutableList()
}
}
​private fun save() {
prefs.edit().putString("json", toJson().toString()).apply()
}
​private fun defaultControls(): List<InstantControl> = listOf(
// Media & Playback
InstantControl("pause", "pause, pause music", "pause", true),
InstantControl("play pause", "play pause, play music, resume music", "play pause", true),
InstantControl("next song", "next song, next track, skip song", "next song", true),
InstantControl("previous song", "previous song, previous track", "previous song", true),
// Navigation & System Chrome
InstantControl("home", "go home, home screen", "home", true),
InstantControl("back", "go back", "back", true),
InstantControl("recents", "recent apps, recents", "recents", true),
InstantControl("notifications", "show notifications, open notifications", "notifications", true),
InstantControl("close notifications", "close notifications", "close notifications", true),
InstantControl("clear notifications", "clear notifications", "clear notifications", false),
InstantControl("quick settings", "quick settings", "quick settings", true),
InstantControl("power menu", "power menu", "power menu", true),
InstantControl("split screen", "split screen", "split screen", true),
InstantControl("screenshot", "take screenshot, screenshot", "screenshot", true),
InstantControl("lock screen", "lock screen, lock phone", "lock screen", true),
// Hardware & Quick Toggles
InstantControl("flashlight on", "flashlight on, torch on", "flashlight on", true),
InstantControl("flashlight off", "flashlight off, torch off", "flashlight off", true),
InstantControl("volume up", "volume up, louder", "volume up", true),
InstantControl("volume down", "volume down, quieter", "volume down", true),
InstantControl("mute", "mute, mute volume", "mute", true),
InstantControl("wifi on", "wifi on", "wifi on", true),
InstantControl("wifi off", "wifi off", "wifi off", true),
InstantControl("bluetooth on", "bluetooth on", "bluetooth on", true),
InstantControl("bluetooth off", "bluetooth off", "bluetooth off", true),
InstantControl("location on", "location on", "location on", true),
InstantControl("location off", "location off", "location off", true),
InstantControl("hotspot on", "hotspot on", "hotspot on", true),
InstantControl("hotspot off", "hotspot off", "hotspot off", true),
InstantControl("nfc on", "nfc on", "nfc on", true),
InstantControl("nfc off", "nfc off", "nfc off", true),
InstantControl("dnd on", "do not disturb on, dnd on", "dnd on", true),
InstantControl("dnd off", "do not disturb off, dnd off", "dnd off", true),
InstantControl("battery saver on", "battery saver on", "battery saver on", true),
InstantControl("battery saver off", "battery saver off", "battery saver off", true),
InstantControl("dark mode on", "dark mode on", "dark mode on", true),
InstantControl("dark mode off", "dark mode off", "dark mode off", true),
// Scroll, Swipe, Zoom & Edit
InstantControl("scroll down", "scroll down", "scroll down", true),
InstantControl("scroll up", "scroll up", "scroll up", true),
InstantControl("scroll left", "scroll left", "scroll left", true),
InstantControl("scroll right", "scroll right", "scroll right", true),
InstantControl("scroll to top", "scroll to top", "scroll to top", true),
InstantControl("scroll to bottom", "scroll to bottom", "scroll to bottom", true),
InstantControl("swipe left", "swipe left", "swipe left", true),
InstantControl("swipe right", "swipe right", "swipe right", true),
InstantControl("swipe up", "swipe up", "swipe up", true),
InstantControl("swipe down", "swipe down", "swipe down", true),
InstantControl("refresh", "refresh page, refresh", "refresh", true),
InstantControl("zoom in", "zoom in", "zoom in", true),
InstantControl("zoom out", "zoom out", "zoom out", true),
InstantControl("press enter", "press enter, hit enter", "press enter", true),
InstantControl("copy", "copy this, copy", "copy", true),
InstantControl("cut", "cut this, cut", "cut", true),
InstantControl("paste", "paste it, paste", "paste", true),
InstantControl("select all", "select all", "select all", true),
// Camera, Alarms & Timers
InstantControl("take a photo", "take a photo", "take a photo", true),
InstantControl("take a selfie", "take a selfie", "take a selfie", true),
InstantControl("record a video", "record a video", "record a video", true),
InstantControl("show alarms", "show alarms", "show alarms", true),
InstantControl("show timers", "show timers", "show timers", true),
InstantControl("stop timer", "stop timer", "stop timer", true),
InstantControl("stop alarm", "stop alarm", "stop alarm", true),
// Calls
InstantControl("answer call", "answer call", "answer call", true),
InstantControl("hang up", "hang up, end call", "hang up", true),
InstantControl("speaker on", "speaker on", "speaker on", true),
InstantControl("speaker off", "speaker off", "speaker off", true),
InstantControl("redial", "redial", "redial", false),
InstantControl("call back", "call back", "call back", false),
// Settings Deep Links
InstantControl("settings", "open settings, settings", "settings", true),
InstantControl("wifi settings", "wifi settings", "wifi settings", true),
InstantControl("bluetooth settings", "bluetooth settings", "bluetooth settings", true),
InstantControl("display settings", "display settings", "display settings", true),
InstantControl("apps settings", "apps settings", "apps settings", true),
InstantControl("storage settings", "storage settings", "storage settings", true),
InstantControl("location settings", "location settings", "location settings", true),
InstantControl("developer settings", "developer settings", "developer settings", true),
InstantControl("accessibility settings", "accessibility settings", "accessibility settings", true),
// System App Launches
InstantControl("open camera", "open camera", "open camera", true),
InstantControl("open clock", "open clock", "open clock", true),
InstantControl("open calculator", "open calculator", "open calculator", true),
InstantControl("open calendar", "open calendar", "open calendar", true),
InstantControl("open contacts", "open contacts", "open contacts", true),
InstantControl("open messages", "open messages", "open messages", true),
InstantControl("open gallery", "open gallery", "open gallery", true),
InstantControl("open browser", "open browser", "open browser", true),
InstantControl("open maps", "open maps", "open maps", true),
InstantControl("open music", "open music", "open music", true),
InstantControl("open email", "open email", "open email", true)
)
}
