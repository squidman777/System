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

class Admin : DeviceAdminReceiver()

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
    val drill get() = p.getString("testedOn", null) == drillVersion && !p.getBoolean("recovering", false)
    val selected get() = set("games") + set("browsers")
    val family get() = p.getBoolean("family", false)
    val strict get() = p.getBoolean("strict", false)
    val remaining get() = allowance.remaining(today, now, boot)
    fun installed(name: String) = runCatching {
        val pm = c.packageManager
        val info = pm.getApplicationInfo(name, 0)
        info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 &&
            pm.getInstallSourceInfo(name).installingPackageName == "com.android.vending" &&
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

    private fun eligible(name: String): Boolean {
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
            store { putInt("fail", 0); remove("until") }
            return true
        }
        val count = (p.getInt("fail", 0) + 1).coerceAtMost(12)
        store {
            putInt("fail", count); putLong("attempt", now); putInt("attemptBoot", boot)
            putLong("until", System.currentTimeMillis() + Code.delayMs(count))
        }
        return false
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
            policies.getInt("IncognitoModeAvailability") == 1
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
        check(dnsFlags.all { device.getUserRestrictions(admin).getBoolean(it) })
        if (!chromeMatches()) {
            store { putBoolean("chromeTouched", true) }
            device.setApplicationRestrictions(admin, chrome, Bundle().apply {
                putBoolean("ForceGoogleSafeSearch", true)
                putInt("ForceYouTubeRestrict", 2)
                putInt("IncognitoModeAvailability", 1)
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
        val flags = if (owner) device.getUserRestrictions(admin) else Bundle()
        val missing = set("browsers").filter {
            !owner || !eligible(it) || !device.isPackageSuspended(admin, it)
        }
        return OwnerSnapshot(owner, !family || (owner && dnsMatches(provider)),
            flags.getBoolean(UserManager.DISALLOW_CONFIG_PRIVATE_DNS),
            flags.getBoolean(UserManager.DISALLOW_CONFIG_VPN),
            !family || (owner && chromeMatches()), !strict || (owner && device.isUninstallBlocked(admin, c.packageName)),
            strictFlags.filterNot { flags.getBoolean(it) }, missing)
            .failures(family, strict, p.getBoolean("recovering", false))
    }

    private fun enforceStrict() {
        device.setUninstallBlocked(admin, c.packageName, true)
        strictFlags.forEach { device.addUserRestriction(admin, it) }
        check(strictFlags.all { device.getUserRestrictions(admin).getBoolean(it) })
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

    private fun releaseAll(): Boolean {
        store {
            selected.forEach { remove("signer.$it") }
            remove("approved"); remove("games"); remove("browsers"); remove("strict"); remove("family")
            putBoolean("recovering", true); remove("drill"); remove("testedOn")
        }
        alarm.cancel(event)
        val results = strictFlags.map { runCatching { device.clearUserRestriction(admin, it) } } +
            runCatching { device.setUninstallBlocked(admin, c.packageName, false) } +
            runCatching { removeFamily() } + runCatching { packages(emptySet()) }
        val ok = results.all { it.isSuccess } && !device.isUninstallBlocked(admin, c.packageName) &&
            (strictFlags + dnsFlags).none { device.getUserRestrictions(admin).getBoolean(it) }
        if (ok) store { remove("recovering"); remove("boot") }
        return ok
    }

    suspend fun request(input: CharArray, action: String, choices: Set<String> = emptySet(),
                        dns: Boolean = false, consent: Boolean = false, host: String = FAMILY): String = withContext(worker) {
        var authorized = false
        var activatingStrict = false
        var changingDns = false
        val priorFilter = family
        val oldProvider = provider
        try {
            if (!configured || !authorize(input)) return@withContext "Authorization failed or cooling down. Retry later (up to 15 min)."
            if (action == "check") return@withContext "Code verified"
            if (!available) {
                return@withContext "Requires a non-debug Device Owner installation."
            }
            if (action == "approve") {
                // Approve the completed reduced plan for this date only.
                val day = c.db().journal().get(today)
                if (day == null || !day.daytimeDone()) {
                    return@withContext "Finish today’s available daytime objectives first."
                }
                store { putLong("approved", today) }
                return@withContext "Reduced commitments authorized for today only."
            }
            authorized = true
            when (action) {
                "recover" -> {
                    check(releaseAll())
                    store { putString("result", "Restrictions removed. Device ownership remains.") }
                }
                "drill" -> {
                    check(consent && !strict && audit().isEmpty())
                    check(family || set("affected").any { device.isPackageSuspended(admin, it) })
                    check(releaseAll())
                    store { putString("testedOn", drillVersion); putString("result", "Recovery readback passed. Verify manually on the phone.") }
                }
                "strict" -> {
                    check(strictEligible(consent, drill, BuildConfig.BUILD_TYPE,
                        !Build.FINGERPRINT.contains("generic") && !Build.MODEL.contains("sdk", true)))
                    check(!strict && audit().isEmpty())
                    activatingStrict = true
                    enforceStrict()
                    store { putBoolean("strict", true) }
                    store { putString("result", "Strict policies read back. Test recovery now.") }
                }
                "apply" -> {
                    check(consent && !p.getBoolean("recovering", false))
                    check(choices.all { it in games || it in sources } && choices.all { installed(it) })
                    check(choices.none { it in games } || exact)
                    val identities = choices.associateWith { signer(it) }
                    val currentPlan = c.getSharedPreferences("appearance", Context.MODE_PRIVATE).plan()
                    if (dns) {
                        check(host == FAMILY || host == ADULT)
                        changingDns = true
                        applyFamily(host)
                    } else if (p.getBoolean("dnsTouched", false)) {
                        changingDns = true
                        removeFamily()
                    }
                    store {
                        (selected - choices).forEach { remove("signer.$it") }
                        identities.forEach { (name, identity) -> putString("signer.$name", identity) }
                        putBoolean("school", currentPlan.school)
                        putInt("exam", currentPlan.exam)
                        putLong("examDate", currentPlan.examDate)
                        putBoolean("family", dns)
                        putString("provider", host)
                        putStringSet("games", choices.intersect(games.keys))
                        putStringSet("browsers", choices.intersect(sources.keys))
                    }
                    changingDns = false
                    sync()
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
                strictFlags.forEach { runCatching { device.clearUserRestriction(admin, it) } }
                runCatching { device.setUninstallBlocked(admin, c.packageName, false) }
                store { remove("strict"); remove("testedOn") }
            }
            "Action incomplete. Refresh readback. Check alarms, DNS and app eligibility or use authorized recovery."
        } finally { input.fill(' ') }
    }

    private fun sync() {
        if (!available) return
        if (p.getBoolean("recovering", false)) { check(releaseAll()); return }
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val left = minOf(remaining, (midnight - System.currentTimeMillis()).coerceAtLeast(0))
        val open = left > 0 && exact && runCatching {
            alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                minOf(allowance.start + WINDOW, now + left), event)
        }.isSuccess
        // Always attempt independent controls, even if a different subsystem failed.
        val packagesOk = runCatching { packages(targets(set("games"), set("browsers"), open)) }.isSuccess
        val strictOk = !strict || runCatching {
            if (strictFlags.any { !device.getUserRestrictions(admin).getBoolean(it) } ||
                !device.isUninstallBlocked(admin, c.packageName)) enforceStrict()
        }.isSuccess
        val dnsOk = !family || runCatching {
            if (!dnsMatches(provider) || dnsFlags.any { !device.getUserRestrictions(admin).getBoolean(it) } ||
                !chromeMatches()) applyFamily(provider)
        }.isSuccess
        check(packagesOk && strictOk && dnsOk && audit().isEmpty())
        store { putString("result", if (selected.any { !eligible(it) }) "Review excluded or missing apps."
            else "Suspension readback checked. Verify browser and DNS on device.") }
    }

    suspend fun reconcile(action: String? = null) = withContext(worker) {
        if (!available || !configured) return@withContext
        runCatching {
            if (action == Intent.ACTION_MY_PACKAGE_REPLACED) store { remove("drill"); remove("testedOn") }
            if (action == Intent.ACTION_DATE_CHANGED || action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == Intent.ACTION_BOOT_COMPLETED) store { remove("boot") }
            sync()
        }.onFailure { store { putString("result", "Policy check failed. Verify or recover.") } }
    }

    val provider get() = p.getString("provider", FAMILY) ?: FAMILY
    val gamesManaged get() = available && set("games").isNotEmpty()
    // Keep the entertainment commitment independent of editable study preferences.
    private fun minimum(rows: List<Day>): Int {
        val approvedPlan = Plan(p.getBoolean("school", true), 0, -1, -1, p.getInt("exam", -1),
            p.getLong("examDate", -1), "")
        return assign(today, rows.filter { it.date < today }, approvedPlan)?.minutes ?: 1
    }
    private val approved get() = p.getLong("approved", -1) == today
    val exhausted get() = gamesManaged && allowance.day == today && remaining == 0L &&
        allowance.boot == boot && now - allowance.start >= WINDOW

    fun entertainment(day: Day, rows: List<Day>): String = when {
        !gamesManaged -> "Entertainment · unmanaged"
        remaining > 0 -> "Entertainment · ${(remaining + 59999) / 60000} min remaining"
        allowance.day >= today -> "Entertainment · no time left today"
        !day.daytimeDone() -> "Entertainment · finish daytime objectives"
        !day.mayUnlock(minimum(rows), approved) -> "Reduced workload · trusted approval needed"
        !exact -> "Alarms & reminders permission needed"
        else -> "30 min available · start in Protection center"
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
            if (!owner) return "Requires Device Owner"
            val names = (selected + set("affected")).intersect(apps.keys)
            return names.joinToString { name ->
                val status = runCatching { if (!eligible(name)) "review required" else if (device.isPackageSuspended(admin, name)) "suspended" else "available" }
                    .getOrDefault("unverified")
                "${apps[name]} · $status"
            }.ifEmpty { "None selected" }
        }
        return linkedMapOf(
            "Adult website filtering" to when {
                link == null -> "Unverified · no network data"
                running && dns in listOf(FAMILY, ADULT) -> "Resolver observed · filtering unverified"
                else -> "CleanBrowsing not detected"
            },
            "Policy integrity" to runCatching {
                val problems = audit()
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
            "Device Owner" to if (owner) "System is owner" else "System is not owner",
            "Trusted person" to if (configured) "Code configured" else "Not configured",
            "SafeSearch" to policy(managed?.getBoolean("ForceGoogleSafeSearch")),
            "YouTube Restricted Mode · web" to policy(managed?.let { it.getInt("ForceYouTubeRestrict") == 2 }),
            "Incognito disabled" to policy(managed?.let { it.getInt("IncognitoModeAvailability") == 1 }),
            "Restricted browsers" to suspended(alternate),
            "Restricted social apps" to suspended(socialApps),
            "Games" to suspended(games),
            "DNS settings lock" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)),
            "VPN settings lock" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_VPN)),
            "App control restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_APPS_CONTROL)),
            "Safe boot restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_SAFE_BOOT)),
            "Settings reset restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_FACTORY_RESET)),
            "Date and time restriction" to flag(ownerFlags?.getBoolean(UserManager.DISALLOW_CONFIG_DATE_TIME)),
            "Uninstall policy" to flag(runCatching { device.isUninstallBlocked(admin, c.packageName) }.getOrNull()),
            "Strict mode" to if (!strict && ownerFlags != null && strictFlags.any { ownerFlags.getBoolean(it) }) "Partial · check recovery" else if (!strict) "Off" else flag(ownerFlags?.let { b -> strictFlags.all { b.getBoolean(it) } })
        )
    }

    suspend fun begin(): String = withContext(worker) {
        val rows = c.db().journal().all()
        val earned = rows.firstOrNull { it.date == today }?.mayUnlock(minimum(rows), approved) == true ||
            (rows.isNotEmpty() && today - rows.last().date >= 90)
        if (!available || !exact || boot < 0 || set("games").isEmpty() || !allowance.eligible(today, earned))
            return@withContext "Unavailable. Check completion, selected apps, time and alarm access."
        store { putLong("day", today); putLong("start", now); putInt("boot", boot) }
        reconcile()
        message
    }
}
