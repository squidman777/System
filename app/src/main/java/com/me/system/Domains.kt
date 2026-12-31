package com.me.system

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.os.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** User-chosen blocked domains. Visited addresses are never stored. */
object Domains {
    @Volatile private var openUntil = 0L
    private var last = 0L
    private fun p(c: Context) = c.getSharedPreferences("domains", Context.MODE_PRIVATE)
    fun list(c: Context): Set<String> = p(c).getStringSet("list", emptySet())!!.toSet()
    fun save(c: Context, items: Set<String>) = p(c).edit().putStringSet("list", items).apply()
    fun open() = SystemClock.elapsedRealtime() < openUntil
    fun unlock() { openUntil = SystemClock.elapsedRealtime() + 5 * 60 * 1000L }

    fun clean(text: String): String? = text.trim().lowercase()
        .substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringBefore(':').removePrefix("www.").trimEnd('.')
        .takeIf { it.matches(Regex("([a-z0-9-]+\\.)+[a-z0-9-]{2,}")) }

    fun blocked(c: Context, host: String) = !open() && list(c).any { host == it || host.endsWith(".$it") }

    /** A "no such domain" reply for a blocked DNS question, otherwise null. */
    fun refusal(c: Context, q: ByteArray): ByteArray? {
        var i = 12
        val labels = mutableListOf<String>()
        while (i < q.size && q[i].toInt() != 0) {
            val n = q[i].toInt() and 255
            if (n > 63 || i + 1 + n >= q.size) return null
            labels.add(String(q, i + 1, n, Charsets.US_ASCII))
            i += n + 1
        }
        val end = i + 5
        if (end > q.size || !blocked(c, labels.joinToString(".").lowercase())) return null
        return q.copyOf(end).also {
            it[2] = 0x81.toByte(); it[3] = 0x83.toByte()
            it.fill(0, 6, 12)
        }
    }

    private val ADULT = Regex("porn|xvideos|xnxx|xhamster|redtube|brazzers|hentai|rule34|chaturbate|stripchat|" +
        "spankbang|eporner|\\bxxx\\b|\\bnudes?\\b|\\bsex[ +_-]?(video|tube|pic|gif)", RegexOption.IGNORE_CASE)

    /** Chrome only: read the address bar when it is not being typed in. */
    fun check(s: AccessibilityService, pkg: String) {
        val id = when (pkg) {
            "com.android.chrome", "com.brave.browser", "com.microsoft.emmx" -> "url_bar"
            "org.mozilla.firefox" -> "mozac_browser_toolbar_url_view"
            "com.sec.android.app.sbrowser" -> "location_bar_edit_text"
            "com.opera.browser" -> "url_field"
            else -> return
        }
        val bar = s.rootInActiveWindow?.findAccessibilityNodeInfosByViewId("$pkg:id/$id")?.firstOrNull() ?: return
        if (bar.isFocused) return
        val text = bar.text?.toString() ?: return
        val host = clean(text)
        val adult = !open() && ADULT.containsMatchIn(text)
        val now = SystemClock.elapsedRealtime()
        if (now - last < 1500 || !(adult || (host != null && blocked(s, host)))) return
        last = now
        s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        s.startActivity(Intent(s, DomainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }
}

class DomainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val scope = rememberCoroutineScope()
                var code by remember { mutableStateOf("") }
                var entry by remember { mutableStateOf("") }
                var note by remember { mutableStateOf("") }
                var open by remember { mutableStateOf(Domains.open()) }
                var items by remember { mutableStateOf(Domains.list(this)) }
                fun update(next: Set<String>) { Domains.save(this, next); items = next }
                Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(24.dp)
                    .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("BLOCKED DOMAINS", color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(entry, { entry = it.take(200) }, label = { Text("Add domain") }, singleLine = true)
                    Button({
                        val d = Domains.clean(entry)
                        if (d == null) note = "Enter a domain like example.com" else { update(items + d); entry = "" }
                    }) { Text("Block") }
                    OutlinedTextField(code, { code = it.take(128) }, label = { Text("Administrator code") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Button({
                        val input = code.toCharArray(); code = ""
                        scope.launch {
                            if (Guard(this@DomainActivity).pass(input)) {
                                Domains.unlock(); open = true; note = "Unlocked for 5 minutes."
                            } else note = "Not accepted. Wait before retrying."
                        }
                    }, enabled = code.isNotEmpty()) { Text("Unlock") }
                    Text(note, color = Color.White)
                    items.sorted().forEach { d ->
                        Text(d, color = Color.White)
                        if (open) TextButton({ update(items - d) }) { Text("Remove") }
                    }
                    var filter by remember { mutableStateOf(ImageFilter.on(this@DomainActivity)) }
                    Text("Image filter: " + if (filter) "On" else "Off", color = Color.White)
                    Button({ filter = !filter; ImageFilter.set(this@DomainActivity, filter) },
                        enabled = !filter || open) { Text(if (filter) "Turn off (needs code)" else "Turn on") }
                    OutlinedButton({ finish() }) { Text("Close") }
                }
            }
        }
    }
}
