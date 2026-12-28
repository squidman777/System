package com.me.system

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import java.time.LocalDate

@Entity
data class Installation(val firstDay: Long, @PrimaryKey val id: Int = 1)

@Dao
interface InstallationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun initialize(row: Installation)

    @Query("SELECT * FROM Installation WHERE id = 1")
    suspend fun read(): Installation
}

@Database(entities = [Installation::class, Day::class], version = 4, autoMigrations = [androidx.room.AutoMigration(from = 3, to = 4), androidx.room.AutoMigration(from = 1, to = 2), androidx.room.AutoMigration(from = 2, to = 3)])
abstract class SystemDatabase : RoomDatabase() {
    abstract fun installation(): InstallationDao
    abstract fun journal(): Journal
}

suspend fun firstOpened(store: InstallationDao, today: LocalDate): LocalDate {
    store.initialize(Installation(today.toEpochDay()))
    return LocalDate.ofEpochDay(store.read().firstDay)
}
