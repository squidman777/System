package com.me.system

import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    @Test fun fourDistinctDestinations() {
        assertEquals(listOf("Status", "Daily Quests", "History", "Settings"), Destination.entries.map { it.title })
    }

    @Test fun backFromEverySecondaryDestinationReturnsHomeThenExits() {
        Destination.entries.filterNot { it == Destination.Quests }.forEach {
            assertEquals(Destination.Quests, it.back())
            assertNull(it.back()!!.back())
        }
        assertNull(Destination.Quests.back())
    }
}
