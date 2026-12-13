package com.vani.app.data
​import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.vani.app.cloud.GeminiLiveClient
import org.json.JSONArray
import org.json.JSONObject
​class PrefsStore(context: Context) {
​private val sp = context.getSharedPreferences("vani_prefs", Context.MODE_PRIVATE)
private val secureSp = try {
val masterKey = MasterKey.Builder(context)
.setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
.build()
EncryptedSharedPreferences.create(
context,
"vani_secure_prefs",
masterKey,
EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
)
} catch (_: Throwable) {
sp
}
​var pipelineMode: String
get() = sp.getString("pipelineMode", "hybrid") ?: "hybrid"
set(v) = sp.edit().putString("pipelineMode", v).apply()
​var liveModel: String
get() = sp.getString("liveModel", GeminiLiveClient.DEFAULT_MODEL) ?: GeminiLiveClient.DEFAULT_MODEL
set(v) = sp.edit().putString("liveModel", v).apply()
​var silentExecuteFirst: Boolean
get() = sp.getBoolean("silentExecuteFirst", true)
set(v) = sp.edit().putBoolean("silentExecuteFirst", v).apply()
​var speculativeFire: Boolean
get() = sp.getBoolean("speculativeFire", true)
set(v) = sp.edit().putBoolean("speculativeFire", v).apply()
​var warmWss: Boolean
get() = sp.getBoolean("warmWss", true)
set(v) = sp.edit().putBoolean("warmWss", v).apply()
​var diffUiMap: Boolean
get() = sp.getBoolean("diffUiMap", true)
set(v) = sp.edit().putBoolean("diffUiMap", v).apply()
​var webp512: Boolean
get() = sp.getBoolean("webp512", true)
set(v) = sp.edit().putBoolean("webp512", v).apply()
​var dispatch120Hz: Boolean
get() = sp.getBoolean("dispatch120Hz", true)
set(v) = sp.edit().putBoolean("dispatch120Hz", v).apply()
​var multiCursorOverlay: Boolean
get() = sp.getBoolean("multiCursorOverlay", true)
set(v) = sp.edit().putBoolean("multiCursorOverlay", v).apply()
​var localBezier: Boolean
get() = sp.getBoolean("localBezier", true)
set(v) = sp.edit().putBoolean("localBezier", v).apply()
​var vadThresholdDb: Float
get() = sp.getFloat("vadThresholdDb", -36f)
set(v) = sp.edit().putFloat("vadThresholdDb", v).apply()
​var volumeDoubleDown: Boolean
get() = sp.getBoolean("volumeDoubleDown", true)
set(v) = sp.edit().putBoolean("volumeDoubleDown", v).apply()
​var floatingButton: Boolean
get() = sp.getBoolean("floatingButton", false)
set(v) = sp.edit().putBoolean("floatingButton", v).apply()
​var accent: String
get() = sp.getString("accent", "#18181b") ?: "#18181b"
set(v) = sp.edit().putString("accent", v).apply()
​var overlayBg: String
get() = sp.getString("overlayBg", "#ffffff") ?: "#ffffff"
set(v) = sp.edit().putString("overlayBg", v).apply()
​var overlayOpacity: Int
get() = sp.getInt("overlayOpacity", 96)
set(v) = sp.edit().putInt("overlayOpacity", v).apply()
​var overlayOrb: Int
get() = sp.getInt("overlayOrb", 60)
set(v) = sp.edit().putInt("overlayOrb", v).apply()
​var overlayText: Float
get() = sp.getFloat("overlayText", 14.5f)
set(v) = sp.edit().putFloat("overlayText", v).apply()
​var overlayWidth: Int
get() = sp.getInt("overlayWidth", 180)
set(v) = sp.edit().putInt("overlayWidth", v).apply()
​var overlayRadius: Int
get() = sp.getInt("overlayRadius", 20)
set(v) = sp.edit().putInt("overlayRadius", v).apply()
​var overlayOutline: Boolean
get() = sp.getBoolean("overlayOutline", false)
set(v) = sp.edit().putBoolean("overlayOutline", v).apply()
​var widgets: String
get() = sp.getString("widgets", "{"bdark":false,"appDark":false,"orb":true,"music":true,"dim":100,"size":44}")
?: "{}"
set(v) = sp.edit().putString("widgets", v).apply()
​fun hasGeminiKey(): Boolean = getGeminiApiKey().isNotBlank()
​fun getGeminiApiKey(): String = secureSp.getString("gemini_api_key", "") ?: ""
​fun setGeminiApiKey(key: String) {
secureSp.edit().putString("gemini_api_key", key.trim()).apply()
}
​fun set(key: String, value: Any?) {
when (key) {
"pipelineMode" -> pipelineMode = value?.toString() ?: "hybrid"
"liveModel" -> liveModel = value?.toString() ?: GeminiLiveClient.DEFAULT_MODEL
"silentExecuteFirst" -> silentExecuteFirst = asBool(value, true)
"speculativeFire" -> speculativeFire = asBool(value, true)
"warmWss" -> warmWss = asBool(value, true)
"diffUiMap" -> diffUiMap = asBool(value, true)
"webp512" -> webp512 = asBool(value, true)
"dispatch120Hz" -> dispatch120Hz = asBool(value, true)
"multiCursorOverlay" -> multiCursorOverlay = asBool(value, true)
"localBezier" -> localBezier = asBool(value, true)
"vadThresholdDb" -> vadThresholdDb = asFloat(value, -36f)
"volumeDoubleDown" -> volumeDoubleDown = asBool(value, true)
"floatingButton" -> floatingButton = asBool(value, false)
"accent" -> accent = value?.toString() ?: "#18181b"
"overlayBg" -> overlayBg = value?.toString() ?: "#ffffff"
"overlayOpacity" -> overlayOpacity = asInt(value, 96)
"overlayOrb" -> overlayOrb = asInt(value, 60)
"overlayText" -> overlayText = asFloat(value, 14.5f)
"overlayWidth" -> overlayWidth = asInt(value, 180)
"overlayRadius" -> overlayRadius = asInt(value, 20)
"overlayOutline" -> overlayOutline = asBool(value, false)
"widgets" -> widgets = value?.toString() ?: "{}"
}
}
​fun toJson(): JSONObject = JSONObject().apply {
put("pipelineMode", pipelineMode)
put("model", liveModel)
put("liveModel", liveModel)
put("liveModels", JSONArray().put(JSONObject().apply {
put("id", GeminiLiveClient.DEFAULT_MODEL)
put("desc", "Gemini 4 Live · Silent Execute-First")
}))
put("silentExecuteFirst", silentExecuteFirst)
put("speculativeFire", speculativeFire)
put("warmWss", warmWss)
put("diffUiMap", diffUiMap)
put("webp512", webp512)
put("dispatch120Hz", dispatch120Hz)
put("multiCursorOverlay", multiCursorOverlay)
put("localBezier", localBezier)
put("vadThresholdDb", vadThresholdDb.toDouble())
put("volumeDoubleDown", volumeDoubleDown)
put("floatingButton", floatingButton)
put("accent", accent)
put("overlayBg", overlayBg)
put("overlayOpacity", overlayOpacity)
put("overlayOrb", overlayOrb)
put("overlayText", overlayText.toDouble())
put("overlayWidth", overlayWidth)
put("overlayRadius", overlayRadius)
put("overlayOutline", overlayOutline)
put("widgets", widgets)
put("hasGeminiKey", hasGeminiKey())
}
​private fun asBool(v: Any?, def: Boolean): Boolean = when (v) {
is Boolean -> v
is String -> v.equals("true", ignoreCase = true)
else -> def
}
​private fun asInt(v: Any?, def: Int): Int = when (v) {
is Number -> v.toInt()
is String -> v.toIntOrNull() ?: def
else -> def
}
​private fun asFloat(v: Any?, def: Float): Float = when (v) {
is Number -> v.toFloat()
is String -> v.toFloatOrNull() ?: def
else -> def
}
}
