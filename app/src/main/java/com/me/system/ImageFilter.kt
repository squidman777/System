package com.me.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.content.*
import android.graphics.Bitmap
import android.os.PowerManager
import android.view.Display
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.*
import org.tensorflow.lite.Interpreter

/** On-device screen check. Frames stay in memory and are discarded at once. */
class ImageFilter(private val s: AccessibilityService) {
    companion object {
        private val APPS = setOf("com.reddit.frontpage", "org.telegram.messenger", "org.telegram.messenger.web",
            "org.thunderdog.challegram", "com.instagram.android", "com.twitter.android", "com.whatsapp",
            "com.snapchat.android", "com.facebook.katana", "com.discord", "com.android.chrome")
        private fun p(c: Context) = c.getSharedPreferences("imagefilter", Context.MODE_PRIVATE)
        fun on(c: Context) = p(c).getBoolean("on", false)
        fun set(c: Context, value: Boolean) = p(c).edit().putBoolean("on", value).apply()
    }

    private val model by lazy {
        val bytes = s.assets.open("nsfw.tflite").use { it.readBytes() }
        Interpreter(ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() })
    }

    private fun front(): String? = s.rootInActiveWindow?.packageName?.toString()

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                delay(1000)
                val pkg = front() ?: continue
                if (!on(s) || Domains.open() || pkg !in APPS ||
                    !s.getSystemService(PowerManager::class.java).isInteractive) continue
                val frame = capture() ?: continue
                val bad = withContext(Dispatchers.Default) { runCatching { explicit(frame) }.getOrDefault(false) }
                frame.recycle()
                if (bad && front() == pkg) {
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    delay(300)
                    s.startActivity(Intent(s, DomainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                }
            }
        }
    }

    private suspend fun capture(): Bitmap? = suspendCancellableCoroutine { done ->
        s.takeScreenshot(Display.DEFAULT_DISPLAY, s.mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                val copy = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                buffer.close()
                done.resumeWith(Result.success(copy))
            }
            override fun onFailure(errorCode: Int) = done.resumeWith(Result.success(null))
        })
    }

    /** Checks the whole screen and the middle square, where posts usually sit. */
    private fun explicit(frame: Bitmap): Boolean {
        val top = (frame.height - frame.width).coerceAtLeast(0) / 2
        val middle = Bitmap.createBitmap(frame, 0, top, frame.width, minOf(frame.width, frame.height))
        return score(middle) >= 0.7f || score(frame) >= 0.7f
    }

    /** Model classes: drawings, hentai, neutral, porn, sexy. */
    private fun score(image: Bitmap): Float {
        val small = Bitmap.createScaledBitmap(image, 224, 224, true)
        val pixels = IntArray(224 * 224)
        small.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        val input = ByteBuffer.allocateDirect(224 * 224 * 3 * 4).order(ByteOrder.nativeOrder())
        for (c in pixels) {
            input.putFloat((c shr 16 and 255) / 255f)
            input.putFloat((c shr 8 and 255) / 255f)
            input.putFloat((c and 255) / 255f)
        }
        input.rewind()
        val out = Array(1) { FloatArray(5) }
        model.run(input, out)
        return out[0][1] + out[0][3]
    }
}
