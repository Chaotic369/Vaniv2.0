package com.vani.app.service
​import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import org.json.JSONObject
​class VaniMediaListener : NotificationListenerService() {
​companion object {
fun isEnabled(context: Context): Boolean {
val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
return flat.contains(context.packageName)
}
​private fun activeController(context: Context): MediaController? {
if (!isEnabled(context)) return null
return try {
val msm = context.getSystemService(MediaSessionManager::class.java)
val comp = ComponentName(context, VaniMediaListener::class.java)
val list = msm.getActiveSessions(comp)
list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
} catch (_: Throwable) {
null
}
}
​fun currentMediaJson(context: Context): JSONObject? {
val ctrl = activeController(context) ?: return null
val meta = ctrl.metadata
val state = ctrl.playbackState
val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
if (title.isBlank()) return null
val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
val dur = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
val pos = state?.position ?: 0L
val playing = state?.state == PlaybackState.STATE_PLAYING
return JSONObject().apply {
put("key", "${ctrl.packageName}|$title|$artist")
put("app", ctrl.packageName)
put("title", title)
put("artist", artist)
put("dur", dur)
put("pos", pos)
put("playing", playing)
put("art", "")
}
}
​fun control(context: Context, cmd: String, seekMs: Long) {
val ctrl = activeController(context)
if (ctrl != null) {
val tc = ctrl.transportControls
when (cmd.lowercase()) {
"toggle" -> {
if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) tc.pause() else tc.play()
}
"pause" -> tc.pause()
"play" -> tc.play()
"next" -> tc.skipToNext()
"prev" -> tc.skipToPrevious()
"seek" -> tc.seekTo(seekMs)
}
return
}
​// Fallback to AudioManager media key events when NotificationListener is not active.
val am = context.getSystemService(AudioManager::class.java) ?: return
val keyCode = when (cmd.lowercase()) {
"toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
"pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
"play" -> KeyEvent.KEYCODE_MEDIA_PLAY
"next" -> KeyEvent.KEYCODE_MEDIA_NEXT
"prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
else -> return
}
am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
}
}
}
