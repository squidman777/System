package com.me.system

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.app.usage.*
import android.content.*
import android.os.*
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.*

fun Context.hasUsage() = getSystemService(AppOpsManager::class.java)
    .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,applicationInfo.uid,packageName) == AppOpsManager.MODE_ALLOWED

/** Read package transitions only. No nodes, event text or usage history are saved. */
class AppWatch : AccessibilityService() {
    companion object {
        @Volatile var connected = false
            private set
        internal val restriction = kotlinx.coroutines.flow.MutableStateFlow("")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val guard by lazy { Guard(this) }
    private var foreground: String? = null
    private var tick: Job? = null
    private var since = 0L
    private var look: Job? = null
    private val off = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = transition(null)
    }
    private val ops = AppOpsManager.OnOpChangedListener { _, _ ->
        scope.launch { transition(null); guard.reconcile() }
    }
    override fun onServiceConnected() {
        guard.finishSlice(-1)
        connected = true
        ImageFilter(this).start(scope)
        scope.launch { while (isActive) { runCatching { Hunter.refresh(this@AppWatch) }; delay(15000) } }
        // Fallback for any route: VPN switched off without the code is switched back on.
        scope.launch {
            while (isActive) {
                delay(3000)
                runCatching {
                    val g = Guard(this@AppWatch)
                    if (g.vpnInterrupted && Gate.mode(this@AppWatch) == Gate.BLOCK &&
                        !Gate.passed(this@AppWatch)) g.turnVpnOn()
                }
            }
        }
        registerReceiver(off,IntentFilter(Intent.ACTION_SCREEN_OFF))
        getSystemService(AppOpsManager::class.java).startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS,packageName,ops)
        scope.launch { guard.reconcile() }
    }
    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        e.packageName?.toString()?.let { Domains.check(this, it) }
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Some settings pages fill in late: look again once they stop changing.
            val page = e.packageName?.toString()
            if (page != null && Gate.watched(page)) {
                if (look?.isActive != true) look = scope.launch { delay(150); Gate.check(this@AppWatch, page) }
            }
            return
        }
        val pkg = e.packageName?.toString()
        if (pkg != null) scope.launch {
            Pause.check(this@AppWatch, pkg)
            for (wait in longArrayOf(0, 120, 300)) { delay(wait); Gate.check(this@AppWatch, pkg) }
        }
        transition(pkg?.takeIf { it in guard.selected })
    }
    private fun settle() {
        if (since > 0) guard.finishSlice(SystemClock.elapsedRealtime() - since)
        since = 0
    }
    private fun transition(pkg: String?) {
        if (pkg == foreground && tick?.isActive == true) return
        tick?.cancel()
        settle()
        foreground = pkg
        if (pkg == null) return
        tick = scope.launch {
            delay(160)
            while (foreground == pkg && isActive) {
                settle()
                if (!getSystemService(PowerManager::class.java).isInteractive ||
                    getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
                    !guard.eligible(pkg) || pkg !in guard.selected) break
                val usage = hasUsage()
                if (usage && !resumed(pkg)) {
                    delay(300)
                    if (!resumed(pkg)) break
                    continue
                }
                val permanent = pkg in guard.permanent
                val left = if (permanent || !usage) 0 else guard.remaining
                if (left <= 0) {
                    val why = when {
                        permanent -> "Always restricted by administrator."
                        !usage -> "Restore Usage access."
                        guard.exhausted -> "Daily allowance exhausted."
                        else -> "Finish daytime objectives or check approval."
                    }
                    if (foreground == pkg && guard.eligible(pkg)) performGlobalAction(GLOBAL_ACTION_HOME)
                    restriction.value = why
                    alert("Access restricted · $why Tap to return to quest.",47)
                    guard.reconcile()
                    break
                }
                since = SystemClock.elapsedRealtime()
                val slice = minOf(left,10000L)
                guard.reserve(slice)
                delay(slice)
            }
        }
    }
    private fun resumed(pkg: String): Boolean {
        val now = System.currentTimeMillis()
        val events = getSystemService(UsageStatsManager::class.java).queryEvents(now-30000,now) ?: return false
        val e = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
            if (e.eventType == UsageEvents.Event.ACTIVITY_PAUSED && last == e.packageName) last = ""
        }
        return last == null || last == pkg
    }
    override fun onInterrupt() { transition(null) }
    override fun onDestroy() {
        connected = false
        transition(null)
        scope.cancel()
        getSystemService(AppOpsManager::class.java).stopWatchingMode(ops)
        runCatching { unregisterReceiver(off) }
        if (guard.selected.isNotEmpty()) {
            alert("App monitoring disconnected. Restore Accessibility.",48)
            CoroutineScope(Dispatchers.IO).launch { guard.reconcile() }
        }
        super.onDestroy()
    }
}
