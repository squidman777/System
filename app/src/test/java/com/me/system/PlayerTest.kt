package com.me.system

import org.junit.Assert.*
import org.junit.Test

class PlayerTest {
    private val plan = Plan(true, 0, -1, -1, -1, -1, "")
    private val week = (1L..7).map {
        Day(it, it.toInt(), 1, 25, 0, 0, "", mask = 63, clean = true, reserve = 2,
            reps = 5, effort = 6, rested = true, confident = true)
    }

    @Test fun weeklyGate() {
        assertEquals(listOf(1,3,5), week.filter { it.strength }.map { it.number })
        val next = assign(8, week, plan)!!
        assertEquals(1, next.stage)
        assertEquals(1, next.social)
        assertEquals(0, assign(8, week.drop(1), plan)!!.stage)
        assertEquals(0, assign(8, week.map { it.copy(clean = false) }, plan)!!.stage)
        assertEquals(1, assign(8, week.map { it.copy(stage = 2, reserve = 0) }, plan)!!.stage)
    }

    @Test fun chronology() {
        assertNull(assign(7, week, plan))
        assertEquals("Evolution", assign(31, week, plan)!!.phase)
        assertEquals("Ascension", assign(90, week, plan)!!.phase)
        assertNull(assign(91, week, plan))
        assertEquals(560, week.sumOf { it.xp })
        assertEquals('S', rank(6000))
        assertEquals(2, level(120))
    }

    @Test fun schedule() {
        for (mode in 2..3) {
            val pause = assign(8, week, plan.copy(mode = mode))!!
            assertFalse(pause.strength)
            assertEquals(0, pause.minutes)
            assertFalse(pause.workout().contains("squat"))
        }
        val exam = assign(8, week, plan.copy(exam = 5, examDate = 10))!!
        assertEquals(5, exam.subject)
        assertTrue(exam.minutes > 25)
    }

    @Test fun staleDoubleTapCannotEarnTwice() = kotlinx.coroutines.runBlocking {
        val initial = week.first().copy(mask = 0)
        val store = object : Journal {
            var row = initial
            override suspend fun get(date: Long) = row
            override suspend fun save(day: Day) { row = day }
            override suspend fun add(day: Day) = Unit
            override suspend fun note(date: Long, text: String) = Unit
            override suspend fun session(date: Long, text: String) = Unit
            override suspend fun health(date: Long, mode: Int) = Unit
            override suspend fun all() = listOf(row)
            override fun watch() = kotlinx.coroutines.flow.flowOf(listOf(row))
        }
        assertTrue(store.finish(initial, 0))
        assertFalse(store.finish(initial, 0))
        assertFalse(store.finish(store.row, 0))
        assertEquals(10, store.row.xp)
    }
}
