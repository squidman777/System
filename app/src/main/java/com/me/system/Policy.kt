package com.me.system

import android.app.*
import androidx.core.net.toUri
import android.app.admin.*
import android.content.*
import android.content.pm.ApplicationInfo
import android.os.*
import android.provider.Settings
import android.util.Base64
import kotlinx.coroutines.*
import java.time.*
import java.util.concurrent.Executors

class Admin : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        context.getSharedPreferences("guard",0).edit().putBoolean("adminExpected",true).apply()
        context.getSystemService(NotificationManager::class.java).cancel(51)
    }

    // Android Settings owns this dialog. A receiver can supply text but cannot veto removal.
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Removing System administrator protection allows easier uninstall. Cancel and use System → Protection center for trusted-person authorization."

    override fun onDisabled(context: Context, intent: Intent) {
        if (context.getSharedPreferences("guard",0).getBoolean("adminExpected",true))
            context.alert("Protection interrupted · Device Administrator removed. Open Protection center.",51)
    }
}

private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

class PolicyEvent : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(worker).launch {
            try {
                val guard = Guard(context)
                guard.reconcile(intent.action)
            } finally { result.finish() }
        }
    }
}

private fun ByteArray.encoded() = Base64.encodeToString(this, Base64.NO_WRAP)

class Guard(private val c: Context) {
    private val p = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private val device = c.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(c, Admin::class.java)
    private val alarm = c.getSystemService(AlarmManager::class.java)
    private val event = PendingIntent.getBroadcast(c, 1, Intent(c, PolicyEvent::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private val boot get() = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1)
    private val now get() = SystemClock.elapsedRealtime()
    private val today get() = LocalDate.now().toEpochDay()
    init { MyPlan.load(c.getSharedPreferences("appearance", Context.MODE_PRIVATE)) }
    val adminActive get() = device.isAdminActive(admin)
    val adminInterrupted get() = !adminActive && p.getBoolean("adminExpected",false)
    /** Turning filtering on only tightens protection, so it needs no code. */
    fun turnVpnOn(): Boolean {
        if (managedMode || owner || android.net.VpnService.prepare(c) != null) return false
        p.edit().putBoolean("local", true).remove("vpnInterrupted").apply()
        FilterVpn.ensure(c, true)
        return true
    }
    val vpnInterrupted get() = local && !managedMode && p.getBoolean("vpnInterrupted",false)
    val owner get() = device.isDeviceOwnerApp(c.packageName) && device.isAdminActive(admin)
    private val debug get() = c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val exact get() = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
    private val allowance get() = Allowance(p.getLong("day", -1), p.getLong("start", -1), p.getInt("boot", -1))
    private val strictFlags = listOf(UserManager.DISALLOW_APPS_CONTROL, UserManager.DISALLOW_SAFE_BOOT,
        UserManager.DISALLOW_FACTORY_RESET, UserManager.DISALLOW_CONFIG_DATE_TIME)
    private val dnsFlags = listOf(UserManager.DISALLOW_CONFIG_PRIVATE_DNS, UserManager.DISALLOW_CONFIG_VPN)
    private val chrome = "com.android.chrome"
    private fun set(key: String) = p.getStringSet(key, emptySet()).orEmpty().toSet()
    private fun store(edit: SharedPreferences.Editor.() -> Unit) {
        check(p.edit().apply(edit).commit())
    }

    val configured get() = p.contains("hash")
    val available get() = owner && !debug && BuildConfig.BUILD_TYPE != "trial"
    val message get() = p.getString("result", "").orEmpty()
    private val drillVersion get() = "${Build.FINGERPRINT}/${BuildConfig.VERSION_CODE}"
    private fun profile() = drillProfile(drillVersion, signer(c.packageName), provider, local, pinned,
        permanent, daily, selected.associateWith { signer(it) })
    val drill get() = managedMode && family && !p.getBoolean("recovering",false) &&
        runCatching { p.getString("testedOn",null) == profile() }.getOrDefault(false)
    @Suppress("DEPRECATION")
    private fun offline(): Boolean {
        val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
        return cm.allNetworks.none { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@none false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
    }
    private fun effective(key: String) = device.getUserRestrictions(admin).getBoolean(key) &&
        c.getSystemService(UserManager::class.java).hasUserRestriction(key)
    private fun pinnedCorrectly() = device.getAlwaysOnVpnPackage(admin) == c.packageName &&
        !device.isAlwaysOnVpnLockdownEnabled(admin)
    private fun protectedSelf() = c.packageName in device.getUserControlDisabledPackages(admin)
    private fun protectSelf(enable: Boolean) {
        val current = device.getUserControlDisabledPackages(admin).toSet()
        val changed = if (enable) current + c.packageName else current - c.packageName
        if (current != changed) device.setUserControlDisabledPackages(admin,changed.toList())
        check(protectedSelf() == enable)
    }
    val selected get() = set("games") + set("browsers")
    val family get() = p.getBoolean("family", false)
    val strict get() = p.getBoolean("strict", false)
    val local get() = p.getBoolean("local",false)
    val managedMode get() = p.getBoolean("managed",family || strict || selected.isNotEmpty() || set("affected").isNotEmpty() || p.contains("dnsTouched"))
    val permanent get() = set("browsers")
    val daily get() = set("games")
    val pinned get() = p.getBoolean("pinned",false)
    private val meter get() = Meter(p.getLong("meterDay",-1),p.getLong("used",0))
    private val trusted get(): Long {
        val wall = if (Build.VERSION.SDK_INT >= 33) runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull() else null
        val instant = wall ?: if (p.getInt("anchorBoot",-2) == boot)
            p.getLong("anchorWall",0) + now - p.getLong("anchorTime",0) else return -1
        return Instant.ofEpochMilli(instant).atZone(ZoneId.of(p.getString("zone",null) ?: ZoneId.systemDefault().id)).toLocalDate().toEpochDay()
    }
    private fun anchor() {
        if (p.contains("zone")) return
        store {
            putString("zone",ZoneId.systemDefault().id)
            putLong("anchorWall",System.currentTimeMillis()); putLong("anchorTime",now); putInt("anchorBoot",boot)
            if (allowance.day >= today) {
                putLong("meterDay",allowance.day); putLong("used",WINDOW-allowance.remaining(today,now,boot))
            }
        }
    }
    val remaining get() = if (meter.day == today && today == trusted && p.getLong("earned",-1) == today)
        meter.charge(p.getLong("pending",0)).left else 0L
    internal fun reserve(ms: Long) = synchronized(Meter::class.java) {
        store { putLong("pending",ms.coerceIn(0,10000)) }
    }
    internal fun finishSlice(ms: Long) = synchronized(Meter::class.java) {
        if (p.contains("pending")) store {
            putLong("used",meter.charge(if (ms < 0) p.getLong("pending",0) else ms).used)
            remove("pending")
        }
    }
    private suspend fun updateMeter() {
        if (!gamesManaged) return
        anchor()
        val date = trusted
        val rows = c.db().journal().all()
        val earned = rows.firstOrNull { it.date == today }?.mayUnlock(minimum(rows),approved) == true ||
            (rows.isNotEmpty() && today - rows.last().date >= 90)
        synchronized(Meter::class.java) {
            val next = meter.advance(today,date)
            store {
                if (meter.day != next.day) { putLong("meterDay",next.day); putLong("used",0); remove("pending") }
                putLong("earned",if (earned && today == date) today else -1)
            }
        }
    }
    fun installed(name: String) = runCatching {
        val pm = c.packageManager
        val info = pm.getApplicationInfo(name, 0)
        name in catalog && ((name == "com.google.android.youtube" && info.flags and ApplicationInfo.FLAG_SYSTEM != 0) ||
            (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 &&
            pm.getInstallSourceInfo(name).installingPackageName == "com.android.vending")) &&
            (name !in games || info.category == ApplicationInfo.CATEGORY_GAME) &&
            name != android.provider.Telephony.Sms.getDefaultSmsPackage(c) &&
            name != c.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage &&
            name != pm.resolveActivity(Intent(Intent.ACTION_VIEW, "https://example.org".toUri()),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrDefault(false)

    // Retain selections across reinstall, but never transfer them to an unrelated signer.
    private fun signer(name: String): String {
        val info = c.packageManager.getPackageInfo(name, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        val certificates = requireNotNull(info.signingInfo).apkContentsSigners
        return certificates.map {
            java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).encoded()
        }.sorted().joinToString(",")
    }

    internal fun eligible(name: String): Boolean {
        if (!installed(name)) return false
        val expected = p.getString("signer.$name", null)
        // Legacy RC2 restrictions may continue only for the same currently suspended install.
        if (expected == null) return runCatching {
            name in set("affected") && device.isPackageSuspended(admin, name)
        }.getOrDefault(false)
        return runCatching { signer(name) == expected }.getOrDefault(false)
    }

    private fun authorize(input: CharArray): Boolean {
        val left = cooldownRemaining(p.getInt("fail", 0), boot == p.getInt("attemptBoot", -1),
            now, p.getLong("attempt", 0), System.currentTimeMillis(), p.getLong("until", 0))
        if (left > 0) return false
        fun bytes(key: String) = Base64.decode(p.getString(key, ""), Base64.NO_WRAP)
        if (Code.matches(input, bytes("salt"), bytes("hash"))) {
            store {
                putInt("fail", 0)
                remove("until")
            }
            return true
        }
        val count = (p.getInt("fail", 0) + 1).coerceAtMost(12)
        store {
            putInt("fail", count); putLong("attempt", now); putInt("attemptBoot", boot)
            putLong("until", System.currentTimeMillis() + Code.delayMs(count))
        }
        return false
    }

    suspend fun pass(input: CharArray): Boolean = withContext(worker) {
        try { configured && authorize(input) } finally { input.fill(' ') }
    }

    suspend fun setup(input: CharArray): String = withContext(worker) {
        try {
            if (configured || input.size !in 10..128 || input.all { it.isWhitespace() }) return@withContext "Use 10–128 characters for initial setup."
            val salt = Code.salt()
            val digest = Code.derive(input, salt)
            store { putString("salt", salt.encoded()); putString("hash", digest.encoded()) }
            "Code stored. Keep it with your trusted person."
        } finally { input.fill(' ') }
    }

    private fun dnsMatches(host: String) =
        device.getGlobalPrivateDnsMode(admin) == DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME &&
            device.getGlobalPrivateDnsHost(admin) == host

    private fun chromeInstalled() = try {
        c.packageManager.getApplicationInfo(chrome, 0)
        true
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) { false }

    private fun chromeMatches(): Boolean {
        if (!chromeInstalled()) return true
        val policies = device.getApplicationRestrictions(admin, chrome)
        return policies.getBoolean("ForceGoogleSafeSearch") && policies.getInt("ForceYouTubeRestrict") == 2 &&
            policies.getInt("IncognitoModeAvailability") == 1 && policies.getString("DnsOverHttpsMode") == "off"
    }

    private fun applyFamily(host: String) {
        require(host == FAMILY || host == ADULT)
        if (!p.getBoolean("dnsTouched", false)) {
            val mode = device.getGlobalPrivateDnsMode(admin)
            val old = if (mode == DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME)
                device.getGlobalPrivateDnsHost(admin) else null
            check(canAdoptDns(mode == DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, old)) {
                "Choose Automatic or CleanBrowsing in Private DNS first."
            }
            if (chromeInstalled()) check(device.getApplicationRestrictions(admin, chrome).isEmpty)
            store { putBoolean("dnsTouched", true) }
        }
        if (!dnsMatches(host)) {
            check(device.setGlobalPrivateDnsModeSpecifiedHost(admin, host) == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR)
        }
        check(dnsMatches(host))
        dnsFlags.forEach { device.addUserRestriction(admin, it) }
        check(dnsFlags.all(::effective))
        if (!chromeMatches()) {
            store { putBoolean("chromeTouched", true) }
            device.setApplicationRestrictions(admin, chrome, Bundle().apply {
                putBoolean("ForceGoogleSafeSearch", true)
                putInt("ForceYouTubeRestrict", 2)
                putInt("IncognitoModeAvailability", 1)
                putString("DnsOverHttpsMode","off")
            })
            check(chromeMatches())
        }
    }

    private fun removeFamily() {
        if (!p.getBoolean("dnsTouched", false)) return
        val results = dnsFlags.map { runCatching { device.clearUserRestriction(admin, it) } } +
            runCatching {
                if (p.getBoolean("chromeTouched", false) && chromeInstalled()) {
                    device.setApplicationRestrictions(admin, chrome, Bundle())
                    check(device.getApplicationRestrictions(admin, chrome).isEmpty)
                }
            } + runCatching {
                check(device.setGlobalPrivateDnsModeOpportunistic(admin) == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR)
            }
        check(results.all { it.isSuccess })
        check(device.getGlobalPrivateDnsMode(admin) == DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC)
        check(dnsFlags.none { device.getUserRestrictions(admin).getBoolean(it) })
        store { remove("dnsTouched"); remove("chromeTouched") }
    }

    private fun audit(): List<String> {
        fun enforced(key: String) = owner && effective(key)
        val missing = restrictions(permanent,daily,remaining > 0 && exact && AppWatch.connected && c.hasUsage()).filter {
            !owner || !eligible(it) || !device.isPackageSuspended(admin, it)
        }
        return OwnerSnapshot(owner, !family || (owner && dnsMatches(provider)),
            enforced(UserManager.DISALLOW_CONFIG_PRIVATE_DNS),
            enforced(UserManager.DISALLOW_CONFIG_VPN),
            !family || (owner && chromeMatches()), !strict || (owner && device.isUninstallBlocked(admin, c.packageName)),
            strictFlags.filterNot(::enforced), missing)
            .failures(family, strict, p.getBoolean("recovering", false)) + buildList {
                if (strict && (!owner || !protectedSelf())) add("System app controls unlocked")
                if (pinned && (!owner || !pinnedCorrectly())) add("Always-on VPN policy mismatch")
                if (strict && !family) add("Managed DNS missing")
            }
    }

    private fun enforceStrict() {
        protectSelf(true)
        device.setUninstallBlocked(admin, c.packageName, true)
        strictFlags.forEach { device.addUserRestriction(admin, it) }
        check(strictFlags.all(::effective))
        check(device.isUninstallBlocked(admin, c.packageName))
    }

    private fun packages(wanted: Set<String>) {
        val previous = set("affected")
        val active = wanted.filter { eligible(it) }.toSet()
        store { putStringSet("affected", previous + active) }
        val failures = mutableSetOf<String>()
        for (name in previous + active) {
            try {
                val suspend = name in active
                check(device.setPackagesSuspended(admin, arrayOf(name), suspend).isEmpty())
                check(device.isPackageSuspended(admin, name) == suspend)
            } catch (_: Exception) {
                if (runCatching { c.packageManager.getApplicationInfo(name, 0) }.isSuccess) failures.add(name)
            }
        }
        store { putStringSet("affected", active + failures) }
        check(failures.isEmpty())
    }

    private fun removeLegacy() {
        check(!device.isDeviceOwnerApp(c.packageName) && !device.isProfileOwnerApp(c.packageName))
        store { putBoolean("adminExpected",false) }
        try {
            if (adminActive) {
                device.removeActiveAdmin(admin)
                // Removal completes asynchronously after the receiver returns.
                for (attempt in 1..50) {
                    if (!adminActive) break
                    SystemClock.sleep(100)
                }
                check(!adminActive)
            }
            c.getSystemService(NotificationManager::class.java).cancel(51)
        } catch (error: Exception) {
            store { putBoolean("adminExpected",true) }
            throw error
        }
    }

    private fun releaseAll(): Boolean {
        val managed = managedMode || available
        store {
            remove("local"); remove("earned"); remove("vpnInterrupted")
            selected.forEach { remove("signer.$it") }
            remove("approved"); remove("games"); remove("browsers"); remove("strict"); remove("family")
            putBoolean("recovering", true); remove("drill"); remove("testedOn")
        }
        val stopped = runCatching { FilterVpn.ensure(c) }.isSuccess
        alarm.cancel(event)
        if (!managed) {
            if (adminActive || adminInterrupted) removeLegacy()
            if (!stopped) return false
            store { remove("recovering") }
            return true
        }
        if (!available) return false
        val unpin = runCatching { pin(false) }
        val results = strictFlags.map { runCatching { device.clearUserRestriction(admin, it) } } +
            runCatching { device.setUninstallBlocked(admin, c.packageName, false) } +
            runCatching { removeFamily() } + runCatching { packages(emptySet()) } +
            unpin + runCatching { protectSelf(false) }
        val ok = stopped && results.all { it.isSuccess } && !device.isUninstallBlocked(admin, c.packageName) &&
            (strictFlags + dnsFlags).none { device.getUserRestrictions(admin).getBoolean(it) }
        if (ok) store { remove("recovering"); remove("boot"); putBoolean("managed",false) }
        return ok
    }

    private fun pin(on: Boolean) {
        val old = device.getAlwaysOnVpnPackage(admin)
        if (on) check(old == null || old == c.packageName)
        if (on || old == c.packageName) {
            device.setAlwaysOnVpnPackage(admin,if (on) c.packageName else null,false)
            check(if (on) pinnedCorrectly() else device.getAlwaysOnVpnPackage(admin) == null)
        }
        if (!on) store { remove("pinned") }
    }

    suspend fun request(input: CharArray, action: String, choices: Set<String> = emptySet(),
                        dns: Boolean = false, consent: Boolean = false, host: String = FAMILY,
                        limited: Set<String> = choices.intersect(games.keys), vpn: Boolean = false,
                        always: Boolean = false, replacement: CharArray = charArrayOf()): String {
        val started = now
        val all = choices.toSet()
        val timed = limited.toSet()
        return withContext(worker) {
            var authorized = false
            var activatingStrict = false
            var changingDns = false
            val priorFilter = family
            val oldProvider = provider
            try {
                if (!configured || !fresh(started,now) || !authorize(input) || !fresh(started,now)) return@withContext "Authorization failed or cooling down. Retry later (up to 15 min)."
                if (action == "check") return@withContext "Code verified"
                if (action == "rotate") {
                    require(replacement.size in 10..128 && replacement.any { !it.isWhitespace() })
                    val salt = Code.salt()
                    val hash = Code.derive(replacement,salt)
                    check(fresh(started,now))
                    store { putString("salt",salt.encoded()); putString("hash",hash.encoded()) }
                    return@withContext "Code changed"
                }
                if (action == "removeAdmin") {
                    if (owner || managedMode) return@withContext "Managed ownership requires separate deprovisioning."
                    removeLegacy()
                    return@withContext "Device Administrator removed. VPN settings unchanged."
                }
                if (action == "disconnect" || action == "reconnect") {
                    if (managedMode || owner || strict || pinned || p.getBoolean("recovering",false))
                        return@withContext "Use authorized managed configuration or recovery."
                    val enable = action == "reconnect"
                    if (enable && android.net.VpnService.prepare(c) != null)
                        return@withContext "Grant Android VPN permission first, then authorize reconnect."
                    store { putBoolean("local",enable); remove("vpnInterrupted") }
                    FilterVpn.ensure(c,true)
                    if (enable) return@withContext "Reconnect requested. Verify the VPN and resolver."
                    withTimeout(5000) { while (FilterVpn.running()) delay(100) }
                    return@withContext "Filtering VPN stopped. App restrictions unchanged."
                }
                if (action !in listOf("standard","recover","approve") && !available) {
                    return@withContext "Requires a non-debug Device Owner installation."
                }
                if (action == "approve") {
                    // Approve the completed reduced plan for this date only.
                    val day = c.db().journal().get(today)
                    if (day == null || !day.daytimeDone()) {
                        return@withContext "Finish today’s available daytime objectives first."
                    }
                    store { putLong("approved", today) }; reconcile()
                    return@withContext "Reduced commitments authorized for today only."
                }
                authorized = true
                when (action) {
                    "recover" -> {
                        check(releaseAll())
                        store { putString("result", "Restrictions removed. Verify VPN and apps. Ownership unchanged.") }
                    }
                    "drill" -> {
                        check(consent && managedMode && family && !strict && audit().isEmpty())
                        if (!offline()) return@withContext "Disconnect Wi-Fi, Ethernet and mobile data before the drill."
                        val tested = profile()
                        check(releaseAll())
                        withTimeout(5000) { while (FilterVpn.running()) delay(100) }
                        check(offline())
                        store { putString("testedOn", tested); putString("result", "Recovery readback passed. Verify manually on the phone.") }
                    }
                    "strict" -> {
                        check(BuildConfig.BUILD_TYPE == "release" && !debug)
                        check(strictEligible(consent, drill, BuildConfig.BUILD_TYPE,
                            !Build.FINGERPRINT.contains("generic") && !Build.MODEL.contains("sdk", true)))
                        check(managedMode && family && !strict && audit().isEmpty())
                        check(!local || pinned && FilterVpn.status(c).startsWith("VPN connected"))
                        check(daily.isEmpty() || exact && AppWatch.connected && c.hasUsage())
                        activatingStrict = true
                        enforceStrict()
                        store { putBoolean("strict", true) }
                        store { putString("result", "Strict policies read back. Test recovery now.") }
                    }
                    "standard", "apply" -> {
                        val managed = action == "apply"
                        if (strict) return@withContext "Use authorized recovery before changing strict policies."
                        check(managed || !managedMode)
                        if (managed) {
                            check(BuildConfig.BUILD_TYPE in setOf("release","development"))
                            check(dns)
                            val previous = device.getAlwaysOnVpnPackage(admin)
                            check(previous == null || previous == c.packageName && pinned)
                        }
                        check(!always || managed && vpn)
                        // DISALLOW_CONFIG_VPN revokes ordinary VPN grants. DPM grants the
                        // managed always-on provider its own authorization.
                        if (managed) check(vpn == always)
                        else check(!vpn || android.net.VpnService.prepare(c) == null)
                        check(host == FAMILY || host == ADULT)
                        check(consent && !p.getBoolean("recovering", false))
                        check(all.all { installed(it) } && all.containsAll(timed))
                        val identities = all.associateWith { signer(it) }
                        val currentPlan = c.getSharedPreferences("appearance", Context.MODE_PRIVATE).plan()
                        if (managed && dns) {
                            check(host == FAMILY || host == ADULT)
                            changingDns = true
                            applyFamily(host)
                        } else if (managed && p.getBoolean("dnsTouched", false)) {
                            changingDns = true
                            removeFamily()
                        }
                        store {
                            (selected - all).forEach { remove("signer.$it") }
                            identities.forEach { (name, identity) -> putString("signer.$name", identity) }
                            putBoolean("school", currentPlan.school)
                            putInt("exam", currentPlan.exam)
                            putLong("examDate", currentPlan.examDate)
                            putBoolean("family", managed && dns)
                            putBoolean("local",vpn)
                            remove("vpnInterrupted")
                            putBoolean("managed",managed)
                            putBoolean("pinned",always)
                            remove("earned")
                            putString("provider", host)
                            putStringSet("games", timed)
                            putStringSet("browsers", all - timed)
                        }
                        changingDns = false
                        if (managed && !always) pin(false)
                        updateMeter()
                        sync()
                        FilterVpn.ensure(c,true)
                        if ((gamesManaged || !managed && selected.isNotEmpty()) && (!AppWatch.connected || !c.hasUsage()))
                            return@withContext "Settings saved. Enable Accessibility and Usage access, then verify."
                    }
                    else -> error("Invalid request")
                }
                message
            } catch (_: Exception) {
                if (!authorized) return@withContext "Authorization unavailable. Retry on this device."
                // An unrelated selection or alarm failure must not clear the adult policy.
                if (action == "apply" && changingDns) runCatching {
                    if (priorFilter) applyFamily(oldProvider) else removeFamily()
                }
                if (activatingStrict) {
                    runCatching { protectSelf(false) }
                    strictFlags.forEach { runCatching { device.clearUserRestriction(admin, it) } }
                    runCatching { device.setUninstallBlocked(admin, c.packageName, false) }
                    store { remove("strict"); remove("testedOn") }
                }
                "Action incomplete. Refresh readback. Check authorization, VPN consent, DNS and app eligibility or use authorized recovery."
            } finally { input.fill(' '); replacement.fill(' ') }
        }
    }

    private fun sync() {
        if (p.getBoolean("recovering",false)) { check(releaseAll()); return }
        val watching = AppWatch.connected && c.hasUsage()
        if ((gamesManaged || !managedMode && selected.isNotEmpty()) && !watching) c.alert("Check Accessibility and Usage access in Protection center.",48)
        if (selected.any { !eligible(it) }) c.alert("Review excluded or missing apps.",49)
        if (!managedMode) {
            store { putString("result","Standard settings saved. Verify permissions and blocking.") }
            return
        }
        check(available)
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val limit = managedWindow(remaining,midnight - System.currentTimeMillis(),exact,watching)
        val open = limit > 0 && runCatching {
            alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,now + limit,event)
        }.isSuccess
        val packagesOk = runCatching { packages(restrictions(permanent,daily,open)) }.isSuccess
        val strictOk = !strict || runCatching {
            if (!protectedSelf() || !strictFlags.all(::effective) ||
                !device.isUninstallBlocked(admin, c.packageName)) enforceStrict()
        }.isSuccess
        val dnsOk = !family || runCatching {
            if (!dnsMatches(provider) || !dnsFlags.all(::effective) ||
                !chromeMatches()) applyFamily(provider)
        }.isSuccess
        val vpnOk = !pinned || runCatching {
            if (!pinnedCorrectly() || android.net.VpnService.prepare(c) != null) pin(true)
        }.isSuccess
        check(packagesOk && strictOk && dnsOk && vpnOk && audit().isEmpty())
        store { putString("result", if (selected.any { !eligible(it) }) "Review excluded or missing apps."
            else "Suspension readback checked. Verify browser and DNS on device.") }
    }

    suspend fun reconcile(action: String? = null) = withContext(worker) {
        if (!configured) return@withContext
        runCatching {
            if (action == Intent.ACTION_PACKAGE_ADDED && (selected.isNotEmpty() || local || family))
                c.alert("New install. Review app selections in Protection center.",49)
            if (action == Intent.ACTION_MY_PACKAGE_REPLACED) store { remove("drill"); remove("testedOn") }
            if (p.getBoolean("recovering",false)) { check(releaseAll()); return@runCatching }
            val usage = runCatching { updateMeter() }
            if (usage.isFailure) store { remove("earned") }
            sync()
            if (local) FilterVpn.ensure(c)
            check(usage.isSuccess)

        }.onFailure { c.alert("Policy check failed. Open Protection center."); store { putString("result", "Policy check failed. Verify or recover.") } }
    }

    val provider get() = p.getString("provider", FAMILY) ?: FAMILY
    val gamesManaged get() = daily.isNotEmpty()
    // Keep the entertainment commitment independent of editable study preferences.
    private fun minimum(rows: List<Day>): Int {
        val approvedPlan = Plan(p.getBoolean("school", true), 0, -1, -1, p.getInt("exam", -1),
            p.getLong("examDate", -1), "")
        return assign(today, rows.filter { it.date < today }, approvedPlan)?.minutes ?: 1
    }
    private val approved get() = p.getLong("approved", -1) == today
    val exhausted get() = gamesManaged && meter.day == today && meter.left == 0L

    fun entertainment(day: Day, rows: List<Day>): String = when {
        !gamesManaged -> "Entertainment · unmanaged"
        exhausted -> "Daily allowance exhausted"
        !day.daytimeDone() -> "Entertainment · finish daytime objectives"
        !day.mayUnlock(minimum(rows), approved) -> "Reduced workload · trusted approval needed"
        !AppWatch.connected || !c.hasUsage() || managedMode && !exact -> "Check monitoring permissions"
        remaining <= 0 -> "Checking date and eligibility"
        else -> "Entertainment · ${(remaining + 59999) / 60000} min remaining"
    }

    fun report(): Map<String, String> {
        val net = c.getSystemService(android.net.ConnectivityManager::class.java)
        val link = runCatching { net.getLinkProperties(net.activeNetwork) }.getOrNull()
        val dns = link?.privateDnsServerName
        val running = link?.isPrivateDnsActive == true
        val ownerFlags = if (owner) runCatching { device.getUserRestrictions(admin) }.getOrNull() else null
        val managed = if (owner) runCatching { device.getApplicationRestrictions(admin, chrome) }.getOrNull() else null
        fun policy(on: Boolean?) = when {
            !owner -> "Requires Device Owner"
            on == null -> "Unverified"
            on -> "Policy set · verify in Chrome"
            else -> "Not set"
        }
        fun flag(on: Boolean?) = when {
            !owner -> "Requires Device Owner"
            on == null -> "Unverified"
            on -> "Set · Android readback"
            else -> "Off"
        }
        fun suspended(apps: Map<String,String>): String {
            if (!owner) return "Standard · verify selected launches"
            val names = (selected + set("affected")).intersect(apps.keys)
            return names.joinToString { name ->
                val status = runCatching { if (!eligible(name)) "review required" else if (device.isPackageSuspended(admin, name)) "suspended" else "available" }
                    .getOrDefault("unverified")
                "${apps[name]} · $status"
            }.ifEmpty { "None selected" }
        }
        return linkedMapOf(
            "VPN" to FilterVpn.status(c),
            "Entertainment" to when {
                daily.isEmpty() -> "Inactive"
                !AppWatch.connected || !c.hasUsage() || managedMode && !exact -> "Permission required"
                exhausted -> "Exhausted · verify block"
                else -> "Monitor connected · verify launch"
            },
            "App limits" to when {
                selected.isEmpty() -> "None selected"
                selected.any { !eligible(it) } -> "Degraded · review exclusions"
                !managedMode && !AppWatch.connected -> "Permission required"
                else -> "Verify selected apps"
            },
            "Alerts" to if (c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) "Allowed" else "Permission required",
            "Adult website filtering" to when {
                local -> FilterVpn.status(c)
                link == null -> "Unverified · no network data"
                running && dns in listOf(FAMILY, ADULT) -> "Resolver observed · filtering unverified"
                else -> "CleanBrowsing not detected"
            },
            "Policy integrity" to runCatching {
                if (adminInterrupted) return@runCatching "Interrupted · administrator removed"
                if (!managedMode) return@runCatching when {
                    selected.any { !eligible(it) } -> "Degraded · review apps"
                    selected.isNotEmpty() && (!AppWatch.connected || !c.hasUsage()) -> "Permission required"
                    local -> FilterVpn.status(c)
                    else -> "Standard · filtering inactive"
                }
                val problems = audit() + buildList {
                    if (!available) add("Owner unavailable")

                    if (gamesManaged && (!AppWatch.connected || !c.hasUsage() || !exact)) add("Entertainment permissions missing")
                    if (local && !FilterVpn.status(c).startsWith("VPN connected")) add("Check VPN")
                }
                when {
                    problems.isNotEmpty() -> "Check · " + problems.joinToString()
                    !available -> "Owner enforcement unavailable"
                    !family && !strict && selected.isEmpty() -> "No policy selected"
                    family && (!running || dns != provider) -> "Network resolver unverified · check connection"
                    else -> "Policy readback matches · verify actual blocking"
                }
            }.getOrDefault("Readback failed · refresh or recover"),
            "Private DNS" to when {
                link == null -> "Unverified"
                !running -> "Not in use on this network"
                else -> dns ?: "Encrypted · provider unknown"
            },
            "Device Administrator" to when {
                adminActive -> "Active · Android readback"
                adminInterrupted -> "Interrupted · administrator removed"
                else -> "Inactive"
            },
            "Device Owner" to if (owner) "System is owner" else "System is not owner",
            "Trusted person" to if (configured) "Code configured" else "Not configured",
            "Always-on VPN · no lockdown" to flag(runCatching { pinnedCorrectly() }.getOrNull()),
            "System force-stop and data controls" to flag(runCatching { protectedSelf() }.getOrNull()),
            "Chrome Secure DNS off" to policy(managed?.getString("DnsOverHttpsMode") == "off"),
            "SafeSearch" to policy(managed?.getBoolean("ForceGoogleSafeSearch")),
            "YouTube Restricted Mode · web" to policy(managed?.let { it.getInt("ForceYouTubeRestrict") == 2 }),
            "Incognito disabled" to policy(managed?.let { it.getInt("IncognitoModeAvailability") == 1 }),
            "Restricted browsers" to suspended(alternate),
            "Restricted social apps" to suspended(socialApps),
            "Selected apps" to suspended(catalog),
            "DNS settings lock" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)),
            "VPN settings lock" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_VPN)),
            "App control restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_APPS_CONTROL)),
            "Safe boot restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_SAFE_BOOT)),
            "Settings reset restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_FACTORY_RESET)),
            "Date and time restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_DATE_TIME)),
            "Uninstall policy" to flag(runCatching { device.isUninstallBlocked(admin, c.packageName) }.getOrNull()),
            "Strict mode" to if (!strict && ownerFlags != null && strictFlags.any { ownerFlags.getBoolean(it) }) "Partial · check recovery" else if (!strict) "Off" else flag(runCatching { strictFlags.all(::effective) && protectedSelf() && device.isUninstallBlocked(admin,c.packageName) }.getOrNull())
        )
    }

}
