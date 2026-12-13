-keepattributes JavascriptInterface
-keepclassmembers class com.vani.app.bridge.VaniNativeBridge {
@android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.vani.app.overlay.BlackoutControllerBlackoutBridge {
@android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.vani.app.overlay.OverlayManagerOverlayBridge {
@android.webkit.JavascriptInterface <methods>;
}
-keep class com.vani.app.audio.OboeMicController { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn okhttp3.
-dontwarn okio.
