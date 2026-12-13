package com.vani.app.data
​import android.content.Context
import org.json.JSONObject
​class TimerManager(context: Context) {
​private val sp = context.getSharedPreferences("vani_timer", Context.MODE_PRIVATE)
​@Synchronized
fun startCountdown(durationMs: Long, label: String = "Focus") {
sp.edit()
.putBoolean("active", true)
.putString("type", "timer")
.putLong("len", durationMs.coerceAtLeast(1000L))
.putLong("from", System.currentTimeMillis())
.putLong("paused", 0L)
.putString("label", label)
.putBoolean("done", false)
.apply()
}
​@Synchronized
fun togglePause() {
if (!sp.getBoolean("active", false)) return
val paused = sp.getLong("paused", 0L)
val from = sp.getLong("from", System.currentTimeMillis())
val now = System.currentTimeMillis()
if (paused > 0L) {
sp.edit().putLong("from", from + (now - paused)).putLong("paused", 0L).apply()
} else {
sp.edit().putLong("paused", now).apply()
}
}
​@Synchronized
fun restart() {
if (!sp.getBoolean("active", false)) return
val now = System.currentTimeMillis()
val wasPaused = sp.getLong("paused", 0L) > 0L
sp.edit()
.putLong("from", now)
.putLong("paused", if (wasPaused) now else 0L)
.putBoolean("done", false)
.apply()
}
​@Synchronized
fun stop() {
sp.edit().putBoolean("active", false).putBoolean("done", false).apply()
}
​@Synchronized
fun syncFromBlackout(from: Long, paused: Long, done: Boolean, label: String) {
sp.edit()
.putLong("from", from)
.putLong("paused", paused)
.putBoolean("done", done)
.putString("label", label)
.apply()
}
​@Synchronized
fun stateJson(): JSONObject = JSONObject().apply {
put("active", sp.getBoolean("active", false))
put("type", sp.getString("type", "timer"))
put("len", sp.getLong("len", 0L))
put("from", sp.getLong("from", 0L))
put("paused", sp.getLong("paused", 0L))
put("label", sp.getString("label", ""))
put("done", sp.getBoolean("done", false))
}
}
