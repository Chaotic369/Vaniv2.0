package com.vani.app.local
​import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import com.vani.app.VaniApp
import com.vani.app.accessibility.VaniAccessibilityService
import com.vani.app.service.VaniMediaListener
​class SystemActions(private val context: Context) {
​private val mainHandler = Handler(Looper.getMainLooper())
​fun execute(command: String, acc: VaniAccessibilityService?): LocalDispatchOutcome {
val cmd = command.trim().lowercase()
return when (cmd) {
// Media controls
"pause" -> {
VaniMediaListener.control(context, "pause", 0L)
LocalDispatchOutcome(true, false)
}
"play pause" -> {
VaniMediaListener.control(context, "toggle", 0L)
LocalDispatchOutcome(true, false)
}
"next song" -> {
VaniMediaListener.control(context, "next", 0L)
LocalDispatchOutcome(true, false)
}
"previous song" -> {
VaniMediaListener.control(context, "prev", 0L)
LocalDispatchOutcome(true, false)
}
​// Global navigation & system chrome
"home", "back", "recents", "notifications", "quick settings", "power menu",
"split screen", "screenshot", "lock screen" -> {
val ok = acc?.performGlobalCommand(cmd) == true
LocalDispatchOutcome(ok, false)
}
"close notifications" -> {
val ok = acc?.performGlobalCommand("back") == true
LocalDispatchOutcome(ok, false)
}
"clear notifications" -> {
val ok = acc?.tapFirstMatchingText(listOf("clear all", "clear", "dismiss all")) == true
LocalDispatchOutcome(ok, true)
}
​// Hardware & Audio
"flashlight on" -> LocalDispatchOutcome(setFlashlight(true), false)
"flashlight off" -> LocalDispatchOutcome(setFlashlight(false), false)
"volume up" -> LocalDispatchOutcome(adjustVolume(AudioManager.ADJUST_RAISE), false)
"volume down" -> LocalDispatchOutcome(adjustVolume(AudioManager.ADJUST_LOWER), false)
"mute" -> LocalDispatchOutcome(adjustVolume(AudioManager.ADJUST_MUTE), false)
"speaker on" -> LocalDispatchOutcome(setSpeakerphone(true), false)
"speaker off" -> LocalDispatchOutcome(setSpeakerphone(false), false)
​// Connectivity & System Settings Toggles
"wifi on", "wifi off" -> LocalDispatchOutcome(openSettingsPanel(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS), false)
"bluetooth on", "bluetooth off" -> LocalDispatchOutcome(openAction(Settings.ACTION_BLUETOOTH_SETTINGS), false)
"location on", "location off" -> LocalDispatchOutcome(openAction(Settings.ACTION_LOCATION_SOURCE_SETTINGS), false)
"hotspot on", "hotspot off" -> LocalDispatchOutcome(openAction(Settings.ACTION_WIRELESS_SETTINGS), false)
"nfc on", "nfc off" -> LocalDispatchOutcome(openAction(Settings.ACTION_NFC_SETTINGS), false)
"dnd on" -> LocalDispatchOutcome(setDnd(true), false)
"dnd off" -> LocalDispatchOutcome(setDnd(false), false)
"battery saver on", "battery saver off" -> LocalDispatchOutcome(openAction(Settings.ACTION_BATTERY_SAVER_SETTINGS), false)
"dark mode on", "dark mode off" -> LocalDispatchOutcome(openAction(Settings.ACTION_DISPLAY_SETTINGS), false)
​// Scroll / Swipe / Zoom / Edit
"scroll down", "scroll up", "scroll left", "scroll right",
"scroll to top", "scroll to bottom" -> {
val ok = acc?.performScroll(cmd) == true
LocalDispatchOutcome(ok, true)
}
"swipe left", "swipe right", "swipe up", "swipe down" -> {
val ok = acc?.performSwipeDirection(cmd.removePrefix("swipe ").trim()) == true
LocalDispatchOutcome(ok, true)
}
"refresh" -> {
val ok = acc?.performSwipeDirection("down") == true
LocalDispatchOutcome(ok, true)
}
"zoom in" -> LocalDispatchOutcome(acc?.performZoom(true) == true, true)
"zoom out" -> LocalDispatchOutcome(acc?.performZoom(false) == true, true)
"press enter" -> LocalDispatchOutcome(acc?.performEditAction("enter") == true, false)
"copy" -> LocalDispatchOutcome(acc?.performEditAction("copy") == true, false)
"cut" -> LocalDispatchOutcome(acc?.performEditAction("cut") == true, false)
"paste" -> LocalDispatchOutcome(acc?.performEditAction("paste") == true, false)
"select all" -> LocalDispatchOutcome(acc?.performEditAction("select_all") == true, false)
​// Camera, Alarms & Timers
"take a photo" -> LocalDispatchOutcome(openAction(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), false)
"take a selfie" -> LocalDispatchOutcome(openFrontCamera(), false)
"record a video" -> LocalDispatchOutcome(openAction(MediaStore.INTENT_ACTION_VIDEO_CAMERA), false)
"show alarms" -> LocalDispatchOutcome(openAction(AlarmClock.ACTION_SHOW_ALARMS), false)
"show timers" -> LocalDispatchOutcome(openAction(AlarmClock.ACTION_SHOW_TIMERS), false)
"stop timer" -> {
VaniApp.instance.timers.stop()
LocalDispatchOutcome(true, false)
}
"stop alarm" -> LocalDispatchOutcome(openAction(AlarmClock.ACTION_DISMISS_ALARM), false)
​// Calls
"answer call" -> LocalDispatchOutcome(answerOrEndCall(answer = true), false)
"hang up" -> LocalDispatchOutcome(answerOrEndCall(answer = false), false)
"redial", "call back" -> LocalDispatchOutcome(openAction(Intent.ACTION_DIAL), false)
​// Settings Deep Links
"settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_SETTINGS), false)
"wifi settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_WIFI_SETTINGS), false)
"bluetooth settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_BLUETOOTH_SETTINGS), false)
"display settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_DISPLAY_SETTINGS), false)
"apps settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_APPLICATION_SETTINGS), false)
"storage settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), false)
"location settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_LOCATION_SOURCE_SETTINGS), false)
"developer settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), false)
"accessibility settings" -> LocalDispatchOutcome(openAction(Settings.ACTION_ACCESSIBILITY_SETTINGS), false)
​// System App Launches
"open camera" -> LocalDispatchOutcome(openAction(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), false)
"open clock" -> LocalDispatchOutcome(openAction(AlarmClock.ACTION_SHOW_ALARMS), false)
"open calculator" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_CALCULATOR), false)
"open calendar" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_CALENDAR), false)
"open contacts" -> LocalDispatchOutcome(openIntent(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)), false)
"open messages" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_MESSAGING), false)
"open gallery" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_GALLERY), false)
"open browser" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_BROWSER), false)
"open maps" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_MAPS), false)
"open music" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_MUSIC), false)
"open email" -> LocalDispatchOutcome(openCategory(Intent.CATEGORY_APP_EMAIL), false)
​else -> {
if (cmd.startsWith("open ")) {
val pkgOrName = cmd.removePrefix("open ").trim()
LocalDispatchOutcome(launchPackage(pkgOrName), false)
} else {
LocalDispatchOutcome(false, false)
}
}
}
}
​fun launchPackage(packageName: String): Boolean {
return try {
val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
context.startActivity(intent)
true
} catch (_: Throwable) {
false
}
}
​fun webSearch(query: String): Boolean {
val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))
return openIntent(Intent(Intent.ACTION_VIEW, uri))
}
​fun openBlackout(): Boolean {
mainHandler.post { VaniApp.instance.blackoutController.show() }
return true
}
​private fun setFlashlight(on: Boolean): Boolean {
return try {
val cm = context.getSystemService(CameraManager::class.java) ?: return false
val backId = cm.cameraIdList.firstOrNull { id ->
val chars = cm.getCameraCharacteristics(id)
chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
} ?: cm.cameraIdList.firstOrNull() ?: return false
cm.setTorchMode(backId, on)
true
} catch (_: Throwable) {
false
}
}
​private fun adjustVolume(direction: Int): Boolean {
return try {
val am = context.getSystemService(AudioManager::class.java) ?: return false
am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
true
} catch (_: Throwable) {
false
}
}
​private fun setSpeakerphone(on: Boolean): Boolean {
return try {
val am = context.getSystemService(AudioManager::class.java) ?: return false
@Suppress("DEPRECATION")
am.isSpeakerphoneOn = on
true
} catch (_: Throwable) {
false
}
}
​private fun setDnd(on: Boolean): Boolean {
return try {
val nm = context.getSystemService(NotificationManager::class.java) ?: return false
if (!nm.isNotificationPolicyAccessGranted) {
return openAction(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
}
nm.setInterruptionFilter(
if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
else NotificationManager.INTERRUPTION_FILTER_ALL
)
true
} catch (_: Throwable) {
false
}
}
​private fun answerOrEndCall(answer: Boolean): Boolean {
return try {
val tm = context.getSystemService(TelecomManager::class.java) ?: return false
if (answer) {
@Suppress("DEPRECATION")
tm.acceptRingingCall()
true
} else if (Build.VERSION.SDK_INT >= 28) {
@Suppress("DEPRECATION")
tm.endCall()
} else {
false
}
} catch (_: Throwable) {
false
}
}
​private fun openFrontCamera(): Boolean {
val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
putExtra("android.intent.extras.CAMERA_FACING", 1)
putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
}
return openIntent(intent)
}
​private fun openSettingsPanel(panelAction: String, fallbackAction: String): Boolean {
return if (Build.VERSION.SDK_INT >= 29 && openAction(panelAction)) {
true
} else {
openAction(fallbackAction)
}
}
​private fun openCategory(category: String): Boolean {
val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
return openIntent(intent)
}
​private fun openAction(action: String): Boolean = openIntent(Intent(action))
​private fun openIntent(intent: Intent): Boolean {
return try {
intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
context.startActivity(intent)
true
} catch (_: Throwable) {
false
}
}
}
