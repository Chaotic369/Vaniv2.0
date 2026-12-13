package com.vani.app.cloud
​import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
​object ScreenFrameEncoder {
​private const val MAX_DIM = 512
private const val WEBP_QUALITY = 60
​fun encode512Webp(source: Bitmap): ByteArray {
val w = source.width
val h = source.height
val longest = max(w, h)
val scaled = if (longest > MAX_DIM && longest > 0) {
val ratio = MAX_DIM.toFloat() / longest.toFloat()
val nw = max(1, (w * ratio).roundToInt())
val nh = max(1, (h * ratio).roundToInt())
Bitmap.createScaledBitmap(source, nw, nh, true)
} else {
source
}
​val baos = ByteArrayOutputStream(16 * 1024)
val format = if (Build.VERSION.SDK_INT >= 30) {
Bitmap.CompressFormat.WEBP_LOSSY
} else {
@Suppress("DEPRECATION")
Bitmap.CompressFormat.WEBP
}
scaled.compress(format, WEBP_QUALITY, baos)
if (scaled !== source) {
scaled.recycle()
}
return baos.toByteArray()
}
}
