package com.me.system

import org.junit.Assert.*
import org.junit.Test

class CorrectionTest {
    private val day = Day(20000, 1, 0, 40, 0, 0, "")
    private val trained = day.copy(mask = 1, reps = 5, effort = 6, clean = true, reserve = 2, rested = true)

    @Test fun archivedStrengthAndRecoveryStayDistinct() {
        val sickLater = trained.pause(2)
        for (record in listOf(trained, sickLater, trained.copy(mode = 3, minutes = 0))) {
            assertEquals(10, record.xp)
            assertTrue(record.strCredit())
            assertEquals("STR", record.reward(0))
        }
        assertFalse(day.copy(number = 6, mask = 1).strCredit())
        assertFalse(day.copy(mask = 1, mode = 2).strCredit())
        assertFalse(day.copy(mask = 1, effort = 5).strCredit())
    }

    @Test fun healthDoesNotEraseEarlierWorkOrRequireZeroStudy() {
        assertTrue(day.copy(minutes = 0).studyGoal() > 0)
        assertEquals(10, day.pause(1).studyGoal())
        for (mode in 2..3) {
            val paused = day.pause(mode)
            assertTrue(paused.excused(1))
            assertEquals(0, paused.studyGoal())
            assertEquals(0, paused.xp)
            val done = day.copy(mask = 30, sessions = "20,20,").pause(mode)
            assertTrue(done.credited(1))
            assertTrue(done.credited(3))
            assertEquals(40, done.studyGoal())
            assertEquals(40, done.xp)
        }
    }

    @Test fun guidedFeedbackAndProgression() {
        val log = trained.sequence().joinToString(",") { it.goal.toString() }
        val full = trained.copy(work = log)
        assertTrue(full.fullVolume())
        assertTrue(full.ready)
        assertFalse(trained.copy(work = "5,3,").ready)
        assertEquals(2, day.sequence().count { it.name.contains("push-ups") })
        assertTrue(day.pause(3).sequence().isEmpty())
        assertEquals("Easy walk", day.copy(number = 2).sequence().first().name)
    }

    @Test fun entertainmentExcludesBedtimeButCannotBypassDaytime() {
        val daytime = trained.copy(mask = 31, work = trained.sequence().joinToString(",") { it.goal.toString() })
        assertTrue(daytime.mayUnlock(40, false))
        assertFalse(daytime.copy(mask = 30).mayUnlock(40, true))
        assertFalse(daytime.copy(minutes = 20).mayUnlock(40, false))
        val rest = day.pause(2).copy(mask = 1)
        assertFalse(rest.mayUnlock(40, false))
        assertTrue(rest.mayUnlock(40, true))
        assertEquals(socialApps.keys, targets(games.keys, socialApps.keys, true))
    }

    @Test fun noticesReflectBoundaries() {
        assertFalse(progressMessage(110, 10, false).contains("Rank"))
        assertTrue(progressMessage(1190, 10, true).contains("Rank D"))
        assertTrue(progressMessage(1190, 10, true).contains("Level 11"))
    }
}
