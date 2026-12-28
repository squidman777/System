package com.me.system

/** Keep the active policy independent of connectivity, time budgets and journey state. */
data class OwnerSnapshot(
    val owner: Boolean,
    val dnsMatches: Boolean,
    val dnsLocked: Boolean,
    val vpnLocked: Boolean,
    val chromeMatches: Boolean,
    val uninstallLocked: Boolean,
    val missingStrict: List<String>,
    val missingApps: List<String>
) {
    fun failures(filter: Boolean, strict: Boolean, recovering: Boolean): List<String> = buildList {
        if (recovering) add("Recovery incomplete")
        if (!owner && (filter || strict || missingApps.isNotEmpty())) add("Owner missing")
        if (filter) {
            if (!dnsMatches) add("DNS provider mismatch")
            if (!dnsLocked) add("DNS settings unlocked")
            if (!vpnLocked) add("VPN settings unlocked")
            if (!chromeMatches) add("Chrome policy mismatch")
        }
        if (strict) {
            if (!uninstallLocked) add("Uninstall policy missing")
            addAll(missingStrict)
        }
        addAll(missingApps)
    }
}

fun cooldownRemaining(failures: Int, sameBoot: Boolean, elapsed: Long, sinceAttempt: Long,
                      wall: Long, deadline: Long): Long {
    val limit = Code.delayMs(failures)
    return (if (sameBoot) limit - (elapsed - sinceAttempt) else deadline - wall).coerceIn(0L, limit)
}

fun strictEligible(consent: Boolean, verified: Boolean, build: String, physical: Boolean) =
    consent && verified && physical && build in setOf("development", "release")

fun canAdoptDns(automatic: Boolean, host: String?) = automatic || host in setOf(FAMILY, ADULT)

/** A transport change or a different set of suspensions needs a fresh recovery test. */
internal fun drillProfile(build: String, identity: String, host: String, vpn: Boolean, pin: Boolean,
                          permanent: Set<String>, daily: Set<String>, identities: Map<String,String>) =
    listOf(build,identity,host,vpn,pin,permanent.sorted(),daily.sorted(),identities.toSortedMap()).joinToString("|")

internal fun managedWindow(remaining: Long, midnightIn: Long, exact: Boolean, watching: Boolean) =
    if (!exact || !watching) 0L else minOf(remaining,midnightIn).coerceIn(0L,WINDOW)
