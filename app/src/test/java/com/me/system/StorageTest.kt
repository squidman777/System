package com.me.system

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageTest {
    private val store = object : InstallationDao {
        private var row: Installation? = null
        override suspend fun initialize(row: Installation) {
            if (this.row == null) this.row = row
        }
        override suspend fun read() = checkNotNull(row)
    }

    private val start = LocalDate.of(2024, 2, 29)

    @Test fun firstLaunchStoresCalendarDate() = runBlocking {
        assertEquals(start, firstOpened(store, start))
        assertEquals(Installation(start.toEpochDay(), 1), store.read())
    }

    @Test fun laterLaunchAndClockRollbackKeepOriginalDate() = runBlocking {
        firstOpened(store, start)
        assertEquals(start, firstOpened(store, start.plusDays(90)))
        assertEquals(start, firstOpened(store, start.minusDays(1)))
    }
}
