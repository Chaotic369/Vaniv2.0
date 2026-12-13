package com.vani.app.data
​import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
​class AppDataStore(private val context: Context) {
​private val sp = context.getSharedPreferences("vani_apps", Context.MODE_PRIVATE)
​@Synchronized
fun toJson(): JSONObject {
val apps = loadAppsArray()
return JSONObject().apply {
put("apps", apps)
put("actions", JSONArray())
put("aliases", JSONArray())
put("runs", JSONArray())
put("lanes", JSONObject())
}
}
​@Synchronized
fun addApp(packageName: String, label: String, manual: Boolean) {
if (packageName.isBlank()) return
val arr = loadAppsArray()
for (i in 0 until arr.length()) {
if (arr.optJSONObject(i)?.optString("packageName") == packageName) return
}
arr.put(JSONObject().apply {
put("packageName", packageName)
put("label", label.ifBlank { packageName })
put("manual", manual)
})
sp.edit().putString("apps", arr.toString()).apply()
}
​@Synchronized
fun removeApp(packageName: String) {
val arr = loadAppsArray()
val next = JSONArray()
for (i in 0 until arr.length()) {
val obj = arr.optJSONObject(i) ?: continue
if (obj.optString("packageName") != packageName) {
next.put(obj)
}
}
sp.edit().putString("apps", next.toString()).apply()
}
​fun listInstalledApps(): JSONArray {
val pm = context.packageManager
val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
val resolved = pm.queryIntentActivities(intent, 0)
.sortedBy { it.loadLabel(pm)?.toString()?.lowercase().orEmpty() }
val out = JSONArray()
val seen = HashSet<String>()
for (ri in resolved) {
val pkg = ri.activityInfo?.packageName ?: continue
if (!seen.add(pkg)) continue
out.put(JSONObject().apply {
put("p", pkg)
put("label", ri.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg })
})
}
return out
}
​private fun loadAppsArray(): JSONArray {
val raw = sp.getString("apps", null)
return try {
if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
} catch (_: Exception) {
JSONArray()
}
}
}
