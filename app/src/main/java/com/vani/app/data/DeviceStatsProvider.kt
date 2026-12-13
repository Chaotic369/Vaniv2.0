package com.vani.app.data
​import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.util.Calendar
​class DeviceStatsProvider(private val context: Context) {
​fun collectJson(): JSONObject {
val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
val batPct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
val batTempC = tempTenths / 10.0
​val statFs = StatFs(Environment.getDataDirectory().path)
val storTotal = statFs.totalBytes
val storFree = statFs.availableBytes
val storUsed = (storTotal - storFree).coerceAtLeast(0L)
​val am = context.getSystemService(ActivityManager::class.java)
val memInfo = ActivityManager.MemoryInfo()
am.getMemoryInfo(memInfo)
val ramTotal = memInfo.totalMem
val ramUsed = (ramTotal - memInfo.availMem).coerceAtLeast(0L)
​val screenTimeMs = queryTodayScreenTimeMs()
​return JSONObject().apply {
put("batPct", batPct)
put("batCharging", charging)
put("batTempC", batTempC)
put("storUsed", storUsed)
put("storTotal", storTotal)
put("ramUsed", ramUsed)
put("ramTotal", ramTotal)
put("screenTimeMs", screenTimeMs)
}
}
​private fun queryTodayScreenTimeMs(): Long {
return try {
val usm = context.getSystemService(UsageStatsManager::class.java) ?: return -1L
val cal = Calendar.getInstance().apply {
set(Calendar.HOUR_OF_DAY, 0)
set(Calendar.MINUTE, 0)
set(Calendar.SECOND, 0)
set(Calendar.MILLISECOND, 0)
}
val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, System.currentTimeMillis())
if (stats.isNullOrEmpty()) return -1L
var total = 0L
for (u in stats) total += u.totalTimeInForeground
total
} catch (_: Throwable) {
-1L
}
}
}
