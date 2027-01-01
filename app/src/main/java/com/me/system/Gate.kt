package com.me.system

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.os.*
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Best-effort speed bump on System's own administrator, VPN and accessibility pages. Screen text is never stored. */
object Gate {
    const val OFF = 0
    const val TEST = 1
    const val BLOCK = 2
    private const val WAIT = 15 * 60 * 1000L
    private const val PASS = 5 * 60 * 1000L
    private var last = 0L
    @Volatile var showing = false
    private fun p(c: Context) = c.getSharedPreferences("gate", Context.MODE_PRIVATE)
    private fun boot(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1)
    private val now get() = SystemClock.elapsedRealtime()
    fun mode(c: Context) = p(c).getInt("mode", OFF)
    fun setMode(c: Context, mode: Int) = p(c).edit().putInt("mode", mode).apply()
    fun passed(c: Context) = p(c).getInt("passBoot", -2) == boot(c) && now < p(c).getLong("pass", 0)
    fun grant(c: Context) = p(c).edit().putLong("pass", now + PASS).putInt("passBoot", boot(c))
        .remove("wait").apply()
    fun startWait(c: Context) = p(c).edit().putLong("wait", now + WAIT).putInt("waitBoot", boot(c)).apply()
    /** Milliseconds left, or null when no wait is running. A reboot restarts it. */
    fun waitLeft(c: Context): Long? =
        if (p(c).contains("wait") && p(c).getInt("waitBoot", -2) == boot(c))
            (p(c).getLong("wait", 0) - now).coerceAtLeast(0) else null

    private fun texts(n: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (n == null || depth > 30 || out.size > 300) return
        n.text?.let { out.add(it.toString()) }
        n.contentDescription?.let { out.add(it.toString()) }
        for (i in 0 until n.childCount) texts(n.getChild(i), out, depth + 1)
    }

    fun watched(pkg: String) = pkg == "com.android.settings" || pkg == "com.android.vpndialogs" ||
        pkg.startsWith("com.oplus.") || pkg.startsWith("com.coloros.")

    private fun detect(s: AccessibilityService, pkg: String): String? {
        val all = mutableListOf<String>()
        texts(s.rootInActiveWindow, all, 0)
        val label = s.getString(R.string.app_name)
        fun has(part: String) = all.any { it.contains(part, ignoreCase = true) }
        val named = all.any { it == label }
        return when {
            has("deactivation step before uninstall") -> "administrator"
            has("Checks the foreground app for chosen limits") -> "accessibility"
            pkg == "com.android.vpndialogs" && has(label) -> "VPN"
            named && listOf("Downloaded apps", "Downloaded services", "Installed services").any { has(it) } -> "accessibility list"
            has("Private DNS") -> "private DNS"
            named && has("VPN") && (has("always-on") || has("forget") || has("disconnect")) -> "VPN"
            named && has("VPN") && !has("Wi-Fi") && !has("Bluetooth") -> "VPN"
            else -> null
        }
    }

    fun check(s: AccessibilityService, pkg: String) {
        val mode = mode(s)
        if (mode == OFF || !watched(pkg) || now - last < 2000 || !Guard(s).configured) return
        val page = detect(s, pkg) ?: return
        last = now
        if (mode == TEST) s.alert("Gate test: System $page page detected.", 61)
        else if (!passed(s)) {
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            s.startActivity(Intent(s, GateActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            // If Android does not show the code screen, leave the page as before.
            Handler(Looper.getMainLooper()).postDelayed({
                if (!showing) s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }, 1500)
        }
    }
}

class GateActivity : ComponentActivity() {
    override fun onStart() { super.onStart(); Gate.showing = true }
    override fun onStop() { Gate.showing = false; super.onStop() }
    private fun leave() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF8FD8FF))) {
                var code by remember { mutableStateOf("") }
                var note by remember { mutableStateOf("") }
                var tick by remember { mutableIntStateOf(0) }
                val scope = rememberCoroutineScope()
                BackHandler { leave() }
                LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
                val mode = remember(tick) { Gate.mode(this) }
                val open = remember(tick) { Gate.passed(this) }
                val left = remember(tick) { Gate.waitLeft(this) }
                if (left == 0L) { Gate.grant(this); note = "Wait complete. Open for 5 minutes." }
                Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("SYSTEM PROTECTION", color = MaterialTheme.colorScheme.primary)
                    Text("Trusted-person code, or wait 15 minutes. Then open the Settings page again.", color = Color.White)
                    Text("Gate: " + listOf("Off", "Test only", "Blocking")[mode] + if (open) " · unlocked" else "", color = Color.White)
                    OutlinedTextField(code, { code = it.take(128) }, label = { Text("Administrator code") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Button({
                        val input = code.toCharArray(); code = ""
                        scope.launch {
                            note = if (Guard(this@GateActivity).pass(input)) {
                                Gate.grant(this@GateActivity); "Open for 5 minutes."
                            } else "Not accepted. Wait before retrying."
                        }
                    }, enabled = code.isNotEmpty()) { Text("Authorize") }
                    if (!open) Button({ Gate.startWait(this@GateActivity) }, enabled = left == null) {
                        Text(if (left == null) "Start 15-minute wait" else "${left / 60000}:${(left / 1000 % 60).toString().padStart(2, '0')}")
                    }
                    if (mode != Gate.BLOCK) Button({ Gate.setMode(this@GateActivity, Gate.BLOCK) }) { Text("Turn blocking on") }
                    if (mode == Gate.OFF || (open && mode != Gate.TEST))
                        Button({ Gate.setMode(this@GateActivity, Gate.TEST) }) { Text("Test detection only") }
                    if (open && mode != Gate.OFF) Button({ Gate.setMode(this@GateActivity, Gate.OFF) }) { Text("Turn gate off") }
                    Text(note, color = Color.White)
                    OutlinedButton({ leave() }) { Text("Go back") }
                }
            }
        }
    }
}
