package com.vani.app
​import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vani.app.bridge.VaniNativeBridge
import org.json.JSONObject
​class MainActivity : AppCompatActivity() {
​lateinit var webView: WebView
private set
​lateinit var bridge: VaniNativeBridge
private set
​@Volatile
var topInsetPx: Int = 0
private set
​@Volatile
var bottomInsetPx: Int = 0
private set
​@SuppressLint("SetJavaScriptEnabled")
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
WindowCompat.setDecorFitsSystemWindows(window, false)
window.statusBarColor = Color.TRANSPARENT
window.navigationBarColor = Color.TRANSPARENT
​webView = WebView(this)
setContentView(webView)
​webView.settings.apply {
javaScriptEnabled = true
domStorageEnabled = true
allowFileAccess = true
allowFileAccessFromFileURLs = true
allowUniversalAccessFromFileURLs = true
mediaPlaybackRequiresUserGesture = false
cacheMode = WebSettings.LOAD_NO_CACHE
databaseEnabled = true
}
webView.overScrollMode = WebView.OVER_SCROLL_NEVER
webView.webChromeClient = WebChromeClient()
webView.webViewClient = WebViewClient()
​bridge = VaniNativeBridge(this, webView)
webView.addJavascriptInterface(bridge, "VaniNative")
​ViewCompat.setOnApplyWindowInsetsListener(webView) { _, insets ->
val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
topInsetPx = bars.top
bottomInsetPx = bars.bottom
bridge.emit("insets", JSONObject().apply {
put("topPx", topInsetPx)
put("bottomPx", bottomInsetPx)
})
insets
}
​onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
override fun handleOnBackPressed() {
webView.evaluateJavascript("window.__back ? window.__back() : false") { result ->
if (result != "true") {
isEnabled = false
onBackPressedDispatcher.onBackPressed()
isEnabled = true
}
}
}
})
​webView.loadUrl("file:///android_asset/ui/index.html")
}
​fun applyStatusBarColor(hex: String) {
runOnUiThread {
try {
val color = Color.parseColor(hex)
val lum = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
val controller = WindowInsetsControllerCompat(window, window.decorView)
controller.isAppearanceLightStatusBars = lum > 145
controller.isAppearanceLightNavigationBars = lum > 145
} catch (_: Exception) {
}
}
}
​override fun onResume() {
super.onResume()
bridge.attachLiveListeners()
bridge.emit("resume", JSONObject())
}
​override fun onDestroy() {
bridge.detachLiveListeners()
super.onDestroy()
}
}
