package com.vani.app.data
​import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
​class TodoStore(context: Context) {
​private val sp = context.getSharedPreferences("vani_todos", Context.MODE_PRIVATE)
​@Synchronized
fun getJson(): JSONObject {
val raw = sp.getString("json", null)
if (!raw.isNullOrBlank()) {
try {
val obj = JSONObject(raw)
if (obj.optJSONArray("lists") != null) return obj
} catch (_: Exception) {
}
}
val def = defaultTodoJson()
sp.edit().putString("json", def.toString()).apply()
return def
}
​@Synchronized
fun saveJson(data: JSONObject): JSONObject {
sp.edit().putString("json", data.toString()).apply()
return data
}
​@Synchronized
fun everydayTasksJsonString(): String {
val tasks = getJson().optJSONArray("tasks") ?: JSONArray()
val out = JSONArray()
for (i in 0 until tasks.length()) {
val t = tasks.optJSONObject(i) ?: continue
val listId = t.optString("list", "everyday")
if (listId == "everyday" || listId.isBlank()) {
out.put(t)
}
}
return out.toString()
}
​@Synchronized
fun toggleTodo(id: String): String {
val root = getJson()
val tasks = root.optJSONArray("tasks") ?: JSONArray()
for (i in 0 until tasks.length()) {
val t = tasks.optJSONObject(i) ?: continue
if (t.optString("id") == id) {
t.put("done", !t.optBoolean("done", false))
break
}
}
saveJson(root)
return everydayTasksJsonString()
}
​private fun defaultTodoJson(): JSONObject = JSONObject().apply {
put("lists", JSONArray().apply {
put(JSONObject().put("id", "everyday").put("name", "My Everyday").put("builtin", true))
put(JSONObject().put("id", "weekend").put("name", "Weekend Plans").put("builtin", true))
put(JSONObject().put("id", "longterm").put("name", "Long Term").put("builtin", true))
})
put("tasks", JSONArray())
put("version", 1)
}
}
