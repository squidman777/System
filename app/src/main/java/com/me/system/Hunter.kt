package com.me.system

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate

/** Ranks, weekly report, boss quest and the Penalty Zone, all from saved quest records. */
object Hunter {
    const val FROM = 20820L // 2 Jan 2027
    @Volatile var locked = false

    /** Yesterday's study quest missed and today's study not done. Penalties never stack. */
    fun penalty(today: Long, rows: List<Day>): Boolean {
        val y = rows.firstOrNull { it.date == today - 1 && it.date >= FROM && it.mode == 0 } ?: return false
        val t = rows.firstOrNull { it.date == today }
        val missed = !y.done(1) // study only: never push anyone to train without safe equipment
        return missed && (t == null || t.mode == 0 && !t.done(1))
    }

    suspend fun refresh(c: Context) {
        locked = penalty(LocalDate.now().toEpochDay(), c.db().journal().all())
    }

    fun rank(xp: Int) = when {
        xp >= 4000 -> "S"; xp >= 2500 -> "A"; xp >= 1500 -> "B"
        xp >= 800 -> "C"; xp >= 300 -> "D"; else -> "E"
    }
}

@Composable
fun HunterCard(rows: List<Day>) {
    val c = LocalContext.current
    val today = LocalDate.now().toEpochDay()
    val week = rows.filter { today - it.date in 0..6 }
    val xp = rows.sumOf { it.xp }
    val workouts = week.count { it.done(0) }
    val study = week.count { it.done(1) }
    Text("HUNTER RANK ${Hunter.rank(xp)} · $xp XP", color = MaterialTheme.colorScheme.primary)
    Text("Strength ${rows.count { it.done(0) }} · Intellect ${rows.sumOf { it.studied } / 60} · " +
        "Discipline ${rows.count { it.mask == 63 }}")
    Text("Bad day? Still do 1 easy push-up or 5 minutes of study to keep the habit.")
    Text("This week: ${week.count { it.mask == 63 }} full days · $workouts workouts · " +
        "${week.sumOf { it.studied }} study min · ${Pause.count(c, "no")} walked away today")
    Text("Boss quest: 3 workouts ($workouts/3) and 5 study days ($study/5)" +
        if (workouts >= 3 && study >= 5) " — cleared: GATE BREAKER" else "")
    if (Hunter.penalty(today, rows))
        Text("PENALTY ZONE: finish today's study quest to unlock social apps.", color = MaterialTheme.colorScheme.error)
}
