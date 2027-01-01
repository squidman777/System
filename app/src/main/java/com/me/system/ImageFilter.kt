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
    private var hits = 0
    @Volatile private var sure = false
    private fun warn(why: String) {
        if (!warned) { warned = true; s.alert("Image filter cannot run: $why", 62) }
    }

    /** Browsers whose address bar cannot be checked are closed. */
    private val supported = setOf("com.android.chrome", "com.brave.browser", "com.microsoft.emmx",
        "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.opera.browser")
    private fun unsupportedBrowser(pkg: String): Boolean {
        if (pkg in supported) return false
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("http://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg)
        return s.packageManager.queryIntentActivities(web, android.content.pm.PackageManager.MATCH_ALL).isNotEmpty()
    }

    private fun front(): String? = s.rootInActiveWindow?.packageName?.toString()

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                try {
                    run round@{
                delay(if (hits > 0) 350L else 400L)
                val pkg = front() ?: return@round
                if (!on(s) || Domains.open() || pkg == s.packageName || SKIP.any { it in pkg } ||
                    !s.getSystemService(PowerManager::class.java).isInteractive) return@round
                if (unsupportedBrowser(pkg)) {
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    s.alert("This browser is blocked. Use Chrome.", 63)
                    return@round
                }
                val frame = withTimeoutOrNull(3000) { capture() } ?: return@round
                sure = false
                val bad = withContext(Dispatchers.Default) { runCatching { explicit(frame) }.onFailure { warn("model failed") }.getOrDefault(false) }
                frame.recycle()
                // Two checks in a row, so one odd film frame does not block.
                hits = if (bad) hits + 1 else 0
                // Very confident matches act at once; others need a second check.
                if ((sure || hits >= 2) && front() == pkg) {
                    hits = 0
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) // leave the page
                    delay(120)
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    delay(120)
                    s.startActivity(Intent(s, DomainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    hits = 0
                    warn("it hit an error and is retrying")
                    delay(2000)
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
            .any { top ->
                val crop = Bitmap.createBitmap(frame, 0, top, side, side)
                try { score(crop) } finally { if (crop !== frame) crop.recycle() }
            }
    }

    /** Model classes: drawings, hentai, neutral, porn, sexy. */
    private fun score(image: Bitmap, limit: Float = 0.75f): Boolean {
        val half = Bitmap.createScaledBitmap(image, 448, 448, true)
        val small = Bitmap.createScaledBitmap(half, 224, 224, true)
        val pixels = IntArray(224 * 224)
        small.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        if (small !== half) small.recycle()
        if (half !== image) half.recycle()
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
        if (hard >= 0.9f) sure = true
        return hard >= limit // porn and hentai only; "sexy" alone never blocks
    }
}
