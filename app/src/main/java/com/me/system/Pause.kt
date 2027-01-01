package com.me.system

import android.content.*
import android.os.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.delay

/** A short pause before social apps. Only daily counts and a streak are stored. */
object Pause {
    private val APPS = setOf("com.instagram.android", "com.reddit.frontpage", "com.twitter.android",
        "com.snapchat.android", "com.facebook.katana", "com.google.android.youtube")
    private val until = mutableMapOf<String, Long>()
    private fun p(c: Context) = c.getSharedPreferences("pause", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()
    fun count(c: Context, key: String) = p(c).getInt("$key:${today()}", 0)
    fun add(c: Context, key: String) = p(c).edit().putInt("$key:${today()}", count(c, key) + 1).apply()
    fun streak(c: Context) = if (p(c).getLong("day", 0) >= today() - 1) p(c).getInt("streak", 0) else 0
    /** One more day each day you walk away at least once. */
    fun resisted(c: Context) {
        add(c, "no")
        if (p(c).getLong("day", 0) != today())
            p(c).edit().putInt("streak", streak(c) + 1).putLong("day", today()).apply()
    }
    private val asked = mutableMapOf<String, Long>()
    /** Seconds left of the 15-minute wait. It keeps counting while you are away. */
    fun wait(pkg: String): Long {
        val now = SystemClock.elapsedRealtime()
        val start = asked[pkg]?.takeIf { now - it < 30 * 60 * 1000L } ?: now.also { asked[pkg] = it }
        return ((start + 15 * 60 * 1000L - now + 999) / 1000).coerceAtLeast(0)
    }
    fun allow(pkg: String) { asked.remove(pkg); until[pkg] = SystemClock.elapsedRealtime() + 5 * 60 * 1000L }
    fun check(c: Context, pkg: String) {
        if (Hunter.locked && pkg in APPS) {
            (c as? android.accessibilityservice.AccessibilityService)
                ?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
            c.alert("Penalty Zone: finish today's study quest to unlock.", 64)
            return
        }
        if (pkg !in APPS || SystemClock.elapsedRealtime() < (until[pkg] ?: 0L)) return
        c.startActivity(Intent(c, PauseActivity::class.java).putExtra("pkg", pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }
}

class PauseActivity : ComponentActivity() {
    private fun leave() {
        Pause.resisted(this)
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra("pkg") ?: return finish()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
        Pause.add(this, "tries")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var left by remember { mutableLongStateOf(Pause.wait(pkg)) }
                LaunchedEffect(Unit) { while (left > 0) { delay(1000); left = Pause.wait(pkg) } }
                Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp, androidx.compose.ui.Alignment.CenterVertically)) {
                    Text("Take a breath.", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                    Text("Social app tries today: ${Pause.count(this@PauseActivity, "tries")}", color = Color.White)
                    Text("Walked away today: ${Pause.count(this@PauseActivity, "no")}", color = Color.White)
                    Text("Streak: ${Pause.streak(this@PauseActivity)} days", color = Color.White)
                    Button({ leave() }) { Text("Never mind") }
                    OutlinedButton({ Pause.allow(pkg); finish() }, enabled = left == 0L) {
                        Text(if (left > 0) "Wait %d:%02d".format(left / 60, left % 60) else "Open for 5 minutes")
                    }
                }
            }
        }
    }
}
