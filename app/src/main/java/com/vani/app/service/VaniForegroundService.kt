package com.vani.app.service
​import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.vani.app.MainActivity
​class VaniForegroundService : Service() {
​override fun onBind(intent: Intent?): IBinder? = null
​override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
ensureChannel()
val openIntent = PendingIntent.getActivity(
this,
0,
Intent(this, MainActivity::class.java),
PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)
val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
.setContentTitle("Vani Zero-Wait Pipeline")
.setContentText("Oboe 16kHz mic + Sherpa-ONNX + Gemini 4 Live active")
.setSmallIcon(android.R.drawable.ic_btn_speak_now)
.setContentIntent(openIntent)
.setOngoing(true)
.build()
​if (Build.VERSION.SDK_INT >= 30) {
startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
} else {
startForeground(NOTIF_ID, notification)
}
return START_STICKY
}
​private fun ensureChannel() {
if (Build.VERSION.SDK_INT >= 26) {
val nm = getSystemService(NotificationManager::class.java)
if (nm.getNotificationChannel(CHANNEL_ID) == null) {
nm.createNotificationChannel(
NotificationChannel(CHANNEL_ID, "Vani Pipeline", NotificationManager.IMPORTANCE_LOW)
)
}
}
}
​companion object {
private const val CHANNEL_ID = "vani_pipeline_channel"
private const val NOTIF_ID = 4401
​fun start(context: Context) {
val i = Intent(context, VaniForegroundService::class.java)
if (Build.VERSION.SDK_INT >= 26) {
context.startForegroundService(i)
} else {
context.startService(i)
}
}
​fun stop(context: Context) {
context.stopService(Intent(context, VaniForegroundService::class.java))
}
}
}
