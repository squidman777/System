package com.me.system

import org.junit.Test
import org.junit.Assert.*

class ManagedTest {
    @Test fun drillBindsBuildProfileAndSelectedIdentities() {
        fun snapshot(build: String="1", identity: String="a", host: String=FAMILY,
                     vpn: Boolean=true, pin: Boolean=true, swap: Boolean=false, signed: String="x") =
            drillProfile(build,identity,host,vpn,pin,
                setOf(if (swap) "game" else "source"),setOf(if (swap) "source" else "game"),
                mapOf("game" to signed,"source" to "y"))
        listOf(snapshot(build="2"),snapshot(identity="b"),snapshot(host=ADULT),snapshot(vpn=false),
            snapshot(pin=false),snapshot(swap=true),snapshot(signed="z")).forEach { assertNotEquals(snapshot(),it) }
    }
    @Test fun suspensionDeadlineIsNeverLaterThanMidnight() {
        assertEquals(0L,managedWindow(WINDOW,500,false,true))
        assertEquals(0L,managedWindow(WINDOW,500,true,false))
        assertEquals(0L,managedWindow(WINDOW,-1,true,true))
        assertEquals(500L,managedWindow(WINDOW,500,true,true))
        assertEquals(100L,managedWindow(100,500,true,true))
        assertEquals(WINDOW,managedWindow(Long.MAX_VALUE,Long.MAX_VALUE,true,true))
    }
}
