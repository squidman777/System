package com.me.system

import org.junit.Assert.*
import org.junit.Test

class OwnerTest {
    private val healthy = OwnerSnapshot(true, true, true, true, true, true, emptyList(), emptyList())

    @Test fun reportOnlyRequestedPoliciesAndEveryDrift() {
        assertTrue(healthy.failures(true, true, false).isEmpty())
        val missing = OwnerSnapshot(false, false, false, false, false, false,
            listOf("app control", "clock", "safe boot", "reset"), listOf("browser", "source"))
        assertEquals(13, missing.failures(true, true, true).size)
        assertEquals(listOf("browser", "source"), healthy.copy(missingApps = missing.missingApps)
            .failures(false, false, false))
        assertTrue(healthy.copy(dnsMatches = false).failures(true, false, false).isNotEmpty())
        assertTrue(healthy.copy(dnsMatches = false).failures(false, false, false).isEmpty())
    }

    @Test fun onlyTrustedResolversCanBeAdopted() {
        assertTrue(canAdoptDns(true, null))
        assertTrue(canAdoptDns(false, FAMILY))
        assertTrue(canAdoptDns(false, ADULT))
        assertFalse(canAdoptDns(false, null))
        assertFalse(canAdoptDns(false, "example.org"))
    }

    @Test fun rebootDoesNotRestartDelayOrLockPermanently() {
        assertEquals(950, cooldownRemaining(1, true, 1100, 1050, Long.MAX_VALUE, 0))
        assertEquals(500, cooldownRemaining(1, false, 100, 0, 1000, 1500))
        assertEquals(1000, cooldownRemaining(1, false, 100, 0, 0, 90000))
        assertEquals(0, cooldownRemaining(0, false, 0, 0, 0, 100000))
    }

    @Test fun strictRequiresAllGates() {
        for (variant in listOf("trial","candidate","debug","release","development"))
            for (bits in 0..7)
                assertEquals(bits == 7 && variant in listOf("release","development"),
                    strictEligible(bits and 1 != 0, bits and 2 != 0, variant, bits and 4 != 0))
    }

    @Test fun adultSelectionNeverDependsOnAllowance() {
        for (open in listOf(true, false)) {
            val chosen = sources.keys + games.keys + "com.android.phone"
            assertEquals(sources.keys + if (open) emptySet() else games.keys, targets(chosen, chosen, open))
        }
    }
}
