package com.me.system

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Code {
    fun salt() = ByteArray(32).also { SecureRandom().nextBytes(it) }
    fun derive(input: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(input, salt, 600000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            input.fill(' ')
            spec.clearPassword()
        }
    }
    fun matches(input: CharArray, salt: ByteArray, hash: ByteArray) =
        MessageDigest.isEqual(derive(input, salt), hash)
    fun delayMs(failures: Int) = if (failures <= 0) 0L else (1000L shl (failures - 1).coerceAtMost(10)).coerceAtMost(900000)
}

val games = mapOf("com.king.candycrushsaga" to "Candy Crush Saga",
    "com.supercell.clashofclans" to "Clash of Clans", "com.kiloo.subwaysurf" to "Subway Surfers",
    "com.pubg.imobile" to "Battlegrounds Mobile India", "com.dts.freefiremax" to "Free Fire MAX")
val alternate = mapOf("org.mozilla.firefox" to "Firefox", "com.brave.browser" to "Brave", "com.opera.browser" to "Opera")
const val FAMILY = "family-filter-dns.cleanbrowsing.org"
const val WINDOW = 30 * 60 * 1000L

data class Allowance(val day: Long, val start: Long, val boot: Int) {
    fun remaining(today: Long, elapsed: Long, currentBoot: Int): Long {
        if (day != today || boot < 0 || boot != currentBoot || elapsed < start) return 0
        return (WINDOW - (elapsed - start)).coerceAtLeast(0)
    }
    fun eligible(today: Long, earned: Boolean) = earned && day < today
}

fun targets(selected: Set<String>, filtered: Set<String>, open: Boolean) =
    (if (open) emptySet() else selected.intersect(games.keys)) + filtered.intersect(sources.keys)

const val ADULT = "adult-filter-dns.cleanbrowsing.org"
val socialApps = mapOf("com.reddit.frontpage" to "Reddit", "com.twitter.android" to "X",
    "org.telegram.messenger" to "Telegram", "com.tumblr" to "Tumblr", "com.instagram.android" to "Instagram")
val sources = alternate + socialApps

fun Day.requiresApproval(minimum: Int) = mode != 0 || studyGoal() < minimum ||
    (strength && (!strCredit() || !fullVolume()))

fun Day.mayUnlock(minimum: Int, approved: Boolean) =
    daytimeDone() && (!requiresApproval(minimum) || approved)
