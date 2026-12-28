package com.me.system

import org.junit.Assert.*
import org.junit.Test

class Rc4Test {
    private val plan = Plan(true,0,-1,-1,-1,-1,"")

    @Test fun fullJourneyAlternatesAcrossWeeksAndNeverAddsUnprovenLoad() {
        val rows = mutableListOf<Day>()
        for (n in 1L..90) rows += assign(n,rows,plan)!!
        assertNull(assign(91,rows,plan))
        rows.chunked(7).take(12).forEach { week ->
            assertEquals(3,week.count { it.strength })
            assertEquals(2,week.count { !it.strength && it.moves().isNotEmpty() })
            assertEquals(2,week.count { it.moves().isEmpty() })
            assertTrue(week.last().copy(mask=31).mayUnlock(week.last().minutes,false))
        }
        rows.filter { it.strength }.zipWithNext().forEach { (a,b) ->
            assertTrue(b.date - a.date >= 2)
            assertNotEquals(a.routine,b.routine)
            assertNotEquals(a.moves(),b.moves())
            assertEquals(0,b.stage)
            assertEquals("Warm-up",b.sequence().first().name)
        }
    }

    @Test fun overloadRequiresCompleteSetsAndRecovery() {
        val week = mutableListOf<Day>()
        for (n in 1L..7) {
            val d = assign(n,week,plan)!!
            week += d.copy(mask=31,clean=true,effort=6,reserve=2,rested=true,reps=5,
                work=d.sequence().joinToString(","){it.goal.toString()})
        }
        assertEquals(6,assign(8,week,plan)!!.target)
        assertEquals(4,assign(8,week.map { it.copy(rested=false) },plan)!!.target)
        assertEquals(4,assign(8,week.map { it.copy(work="5,2") },plan)!!.target)
        assertTrue(assign(8,week,plan.copy(mode=2))!!.moves().isEmpty())
        assertEquals(week.first().moves(),week.first().copy(routine=0).moves())
    }

    @Test fun budgetsSurviveRestartAndRejectClockChanges() {
        val a = Meter(8,0).charge(600000)
        val restored = Meter(a.day,a.used)
        assertEquals(1200000L,restored.left)
        assertEquals(restored,restored.advance(9,8))
        assertEquals(restored,restored.advance(8,9))
        assertEquals(restored,restored.advance(7,7))
        assertEquals(restored,restored.advance(9,-1))
        val expired = restored.charge(1200000)
        assertEquals(0L,expired.advance(8,8).left)
        assertEquals(WINDOW,expired.advance(9,9).left)
    }

    @Test fun authorizationExpiresAndPermanentSelectionWins() {
        assertTrue(fresh(20,21))
        assertFalse(fresh(20,19))
        assertFalse(fresh(20,30021))
        val permanent = setOf("com.instagram.android")
        val daily = setOf("com.google.android.youtube","com.android.dialer","unknown") + permanent
        assertEquals(permanent,restrictions(permanent,daily,true))
        assertEquals(permanent + "com.google.android.youtube",restrictions(permanent,daily,false))
    }

    @Test fun dnsV4V6AndFailurePaths() {
        for (h in listOf(20,40)) {
            val q = DnsWire.probe
            val b = ByteArray(h+8) + q
            b[0] = if (h==20) 0x45 else 0x60
            b[if (h==20) 9 else 6] = 17
            if (h==20) DnsWire.put(b,2,b.size) else DnsWire.put(b,4,b.size-40)
            DnsWire.put(b,h,45000)
            DnsWire.put(b,h+2,53)
            DnsWire.put(b,h+4,8+q.size)
            assertArrayEquals(q,DnsWire.query(b))
            val response = DnsWire.response(b,null)
            assertEquals(2,response[h+11].toInt() and 15)
            assertEquals(45000,DnsWire.word(response,h+2))
            val reply = q.copyOf().apply { this[2]=0x81.toByte() }
            assertTrue(DnsWire.valid(q,reply))
            assertArrayEquals(reply,DnsWire.response(b,reply).copyOfRange(h+8,b.size))
            reply[0]++
            assertFalse(DnsWire.valid(q,reply))
            assertNull(DnsWire.query(b.copyOf(b.size-1)))
            DnsWire.put(b,h+2,443)
            assertNull(DnsWire.query(b))
        }
        assertEquals("https://doh.cleanbrowsing.org/doh/family-filter/",DnsWire.https(FAMILY))
        assertEquals("https://doh.cleanbrowsing.org/doh/adult-filter/",DnsWire.https(ADULT))
        assertTrue(runCatching { DnsWire.https("other") }.isFailure)
        assertTrue(DnsWire.endpoints(FAMILY).intersect(DnsWire.endpoints(ADULT).toSet()).isEmpty())
        assertTrue(runCatching { DnsWire.endpoints("other") }.isFailure)
    }
}
