package com.me.system

import org.junit.Assert.*
import org.junit.Test

class SecurityTest {
    @Test fun saltedAndDelayed() {
        val input = java.util.UUID.randomUUID().toString()
        val salt = Code.salt()
        val hash = Code.derive(input.toCharArray(), salt)
        assertTrue(Code.matches(input.toCharArray(), salt, hash))
        assertFalse(Code.matches(input.toCharArray(), Code.salt(), hash))
        assertFalse(Code.matches(input.drop(1).toCharArray(), salt, hash))
        assertTrue(Code.delayMs(5) > Code.delayMs(4))
        assertEquals(900000L, Code.delayMs(1234))
    }

    @Test fun sharedWindow() {
        val a = Allowance(3, 900, 4)
        assertEquals(WINDOW, a.remaining(3, 900, 4))
        assertEquals(0, a.remaining(3, 900 + WINDOW, 4))
        assertEquals(0, a.remaining(3, 901, 5))
        assertEquals(0, a.remaining(4, 901, 4))
        assertEquals(0, a.remaining(3, 899, 4))
        assertFalse(a.eligible(3, true))
        assertFalse(a.eligible(2, true))
        assertFalse(a.eligible(4, false))
        assertTrue(a.eligible(4, true))
    }

    @Test fun excludesUnknownAndSeparatesPolicies() {
        val game = games.keys.first()
        val browser = alternate.keys.first()
        val entries = setOf(game, browser, "com.android.phone", "unknown", "com.me.system")
        assertEquals(setOf(game, browser), targets(entries, entries, false))
        assertEquals(setOf(browser), targets(entries, entries, true))
        assertEquals(emptySet<String>(), targets(emptySet(), emptySet(), false))
    }
}
