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
        /** Never checked: System itself, calls and Android's own screens. */
        private val SKIP = listOf("com.android.systemui", "com.android.settings", "com.android.vpndialogs",
            "dialer", "incallui", "telecom", "emergency", "permissioncontroller")
        private fun p(c: Context) = c.getSharedPreferences("imagefilter", Context.MODE_PRIVATE)
        fun on(c: Context) = p(c).getBoolean("on", false)
        fun set(c: Context, value: Boolean) = p(c).edit().putBoolean("on", value).apply()
    }

    private val model by lazy {
        val bytes = s.assets.open("nsfw.tflite").use { it.readBytes() }
        Interpreter(ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() })
    }

    private var warned = false
    private fun warn(why: String) {
        if (!warned) { warned = true; s.alert("Image filter cannot run: $why", 62) }
    }

    private fun front(): String? = s.rootInActiveWindow?.packageName?.toString()

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                delay(1000)
                val pkg = front() ?: continue
                if (!on(s) || Domains.open() || pkg == s.packageName || SKIP.any { it in pkg } ||
                    !s.getSystemService(PowerManager::class.java).isInteractive) continue
                val frame = capture() ?: continue
                val bad = withContext(Dispatchers.Default) { runCatching { explicit(frame) }.onFailure { warn("model failed") }.getOrDefault(false) }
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
        runCatching { s.takeScreenshot(Display.DEFAULT_DISPLAY, s.mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                val copy = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                buffer.close()
                done.resumeWith(Result.success(copy))
            }
            override fun onFailure(errorCode: Int) = done.resumeWith(Result.success(null))
        }) }.onFailure {
            warn("turn the Accessibility service off and on")
            done.resumeWith(Result.success(null))
        }
    }

    /** Checks overlapping squares down the screen, so small or off-centre pictures count. */
    private fun explicit(frame: Bitmap): Boolean {
        val side = minOf(frame.width, frame.height)
        return listOf(0, (frame.height - side) / 2, frame.height - side).distinct()
            .any { score(Bitmap.createBitmap(frame, 0, it, side, side)) }
    }

    /** Model classes: drawings, hentai, neutral, porn, sexy. */
    private fun score(image: Bitmap): Boolean {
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
        val hard = out[0][1] + out[0][3]
        return hard >= 0.6f || (hard >= 0.35f && hard + out[0][4] >= 0.85f)
    }
}
