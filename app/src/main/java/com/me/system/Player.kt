package com.me.system

import androidx.room.*
import kotlinx.coroutines.flow.Flow

val subjects = listOf("Physics", "Mathematics", "Chemistry", "Computer Science", "English", "Malayalam")
val areas = listOf("Training", "Study", "Meditation", "Communication", "Resilience", "Sleep")
val modes = listOf("Normal", "Recovery", "Sick", "Injury")
val pushes = listOf("wall", "high stable counter", "lower stable incline", "floor")

@Entity
data class Day(
    @PrimaryKey val date: Long,
    val number: Int,
    val subject: Int,
    val minutes: Int,
    val stage: Int,
    val social: Int,
    val review: String,
    val mode: Int = 0,
    val mask: Int = 0,
    val sessions: String = "",
    val reps: Int = 0,
    val clean: Boolean = false,
    val effort: Int = 0,
    val reserve: Int = 0,
    val rested: Boolean = false,
    val confident: Boolean = false,
    val reflection: String = "",
    val topic: String = "",
    @ColumnInfo(defaultValue = "''") val work: String = "",
    @ColumnInfo(defaultValue = "-1") val performed: Int = -1,
    @ColumnInfo(defaultValue = "0") val routine: Int = 0
) {
    fun done(i: Int) = mask and (1 shl i) != 0
    val xp get() = mask.countOneBits() * 10 + if (mask == 63) 20 else 0
    val strength get() = mode == 0 && (number - 1) % 7 in listOf(0, 2, 4)
    val target get() = 5 + stage % 6
    val studied get() = sessions.split(',').sumOf { it.toIntOrNull() ?: 0 }
    val phase get() = if (number <= 30) "Foundation" else if (number <= 60) "Evolution" else "Ascension"
    val ready get() = (work.isEmpty() || fullVolume()) && done(0) && reps >= target && clean && effort in 1..7 && reserve >= 2 && rested

    fun workout(): String = when {
        date >= Hunter.FROM && strength && mode == 0 -> "Two rounds, resting 90–120 s:\n" +
            moves().joinToString("\n") { "${it.name}: ${it.goal} ${it.unit}" } + "\nStop for pain or form loss."
        mode >= 2 -> "No exercise. Rest and follow medical guidance. Seek care for concerning symptoms."
        mode == 1 || (number - 1) % 7 >= 5 -> "Recovery day. Rest, or gently move comfortable joints for 5 minutes."
        !strength -> "Walk at a conversational pace for 15 minutes. Finish with gentle mobility."
        else -> "Warm up 5 min with easy marching and arm circles. Two rounds, resting 90–120 s between sets.\n\n" +
            "$target ${pushes[stage / 6]} push-ups · 8 squats · 4 supported lunges per side · 8 glute bridges · " +
            "10 s plank · 4 dead bugs per side · 6 prone W raises.\n\n" +
            "Use stable support. Keep 2 reps in reserve. Stop for pain or form loss. Return to an easier angle if needed."
    }
}

@Dao
interface Journal {
    @Query("UPDATE Day SET reflection = :text WHERE date = :date") suspend fun note(date: Long, text: String)
    @Query("UPDATE Day SET sessions = sessions || :text WHERE date = :date AND (mask & 2) = 0") suspend fun session(date: Long, text: String)
    @Transaction suspend fun mine(date: Long, bits: Int, trained: Boolean) {
        val old = get(date) ?: return
        val row = if (trained) old.copy(reps = 1, effort = 5, reserve = 2, clean = true, rested = true) else old
        save(row.copy(mask = old.mask or bits, performed = old.creditMask() or bits))
    }

    @Transaction suspend fun health(date: Long, mode: Int) {
        val row = get(date) ?: return
        if (mode in 1..3 && mode > row.mode) save(row.pause(mode))
    }

    @Transaction suspend fun logSet(date: Long, expected: Int, count: Int) {
        val old = get(date) ?: return
        val move = old.sequence().getOrNull(expected) ?: return
        if (!old.done(0) && old.entries().size == expected && count in 0..move.goal)
            save(old.copy(work = old.work + "$count,"))
    }
    @Query("SELECT * FROM Day ORDER BY date DESC") fun watch(): Flow<List<Day>>
    @Query("SELECT * FROM Day ORDER BY date DESC") suspend fun all(): List<Day>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(day: Day)
    @Query("SELECT * FROM Day WHERE date = :date") suspend fun get(date: Long): Day?
    @Update suspend fun save(day: Day)

    @Transaction
    suspend fun finish(record: Day, index: Int): Boolean {
        val old = get(record.date) ?: return false
        if (old.excused(index) || (index == 1 && old.studied < old.studyGoal()) || old.done(index) || record.mask != old.mask || record.mode != old.mode || index !in areas.indices) return false
        if (index == 0 && old.strength && (record.effort < 1 || record.reps < 1 && old.entries().drop(1).none { it > 0 })) return false
        val updated = when (index) {
            0 -> old.copy(reps = record.reps, effort = record.effort, clean = record.clean,
                reserve = record.reserve, rested = record.rested)
            3 -> old.copy(confident = record.confident)
            else -> old
        }
        val bit = 1 shl index
        save(updated.copy(mask = old.mask or bit, performed = old.creditMask() or bit))
        return true
    }
}

data class Plan(val school: Boolean, val mode: Int, val weak: Int, val unfinished: Int,
                val exam: Int, val examDate: Long, val topic: String)

fun assign(date: Long, history: List<Day>, plan: Plan): Day? {
    val last = history.maxByOrNull { it.date }
    if (last != null && date <= last.date) return null
    val n = (date - (history.minOfOrNull { it.date } ?: date) + 1).toInt()
    if (n !in 1..90) return null
    var stage = last?.stage ?: 0
    var social = last?.social ?: 0
    var review = ""
    val recent = history.filter { date - it.date in 1..7 }
    if (last != null && (n - 1) / 7 > (last.number - 1) / 7) {
        val lifts = recent.filter { it.strength }
        val peers = recent.filter { it.done(3) && it.mode < 2 }
        val change = when {
            lifts.any { it.done(0) && (!it.clean || it.work.isNotEmpty() && !it.fullVolume() || !it.rested || it.effort > 8 || it.reserve < 1) } -> -1
            lifts.size == 3 && lifts.all { it.ready } && plan.mode == 0 -> 1
            else -> 0
        }
        stage = (stage + change).coerceIn(if (lifts.any { it.routine > 0 } || stage < 0) -2 else 0, 23)
        val shift = when {
            peers.any { !it.confident } -> -1
            peers.count { it.confident } >= 5 -> 1
            else -> 0
        }
        social = (social + shift).coerceIn(0, 2)
        review = "Last 7 days · ${recent.count { it.mask == 63 }} complete. " +
            when (change) {
                1 -> "Three controlled sessions. Use ${pushes[stage / 6]} × ${5 + stage % 6}."
                -1 -> "Ease back for technique, effort or recovery."
                else -> "Hold training until three comfortable sessions."
            } + " Social tier ${social + 1} · ${peers.count { it.confident }} confident days. " +
            "Study · ${recent.sumOf { it.studied }} min."
    }
    val urgent = plan.exam in subjects.indices && plan.examDate - date in 0..7
    val subject = subjects.indices.maxBy { i ->
        val studied = history.filter { it.subject == i && it.done(1) }
        val age = date - (studied.maxOfOrNull { it.date } ?: date - n)
        age.coerceAtMost(30) + (if (i == plan.weak) 4 else 0) +
            (if (i == plan.unfinished) 3 else 0) + (if (urgent && i == plan.exam) 9 else 0) +
            (if (age == 1L) -9 else 0) + (if (studied.any { date - it.date in listOf(3L,7L,14L) }) 4 else 0)
    }
    val base = if (plan.school) 25 else 40
    val extra = if (recent.count { it.done(1) } >= 5) 10 else if (recent.size >= 3 && recent.none { it.done(1) }) -10 else 0
    val minutes = when (plan.mode) {
        2, 3 -> 0
        1 -> 10
        else -> base + extra + if (urgent) 20 else 0
    }
    return Day(date, n, subject, minutes, stage, social, review, plan.mode,
        routine = 1 + (((n - 1) / 7) * 3 + ((n - 1) % 7) / 2) % 2,
        topic = if (subject == plan.unfinished) plan.topic else "")
}

fun level(xp: Int) = xp / 120 + 1
fun rank(xp: Int) = "EDCBAS"[(xp / 1200).coerceIn(0, 5)]

fun Day.mission(i: Int): String {
    if (mode >= 2 && i in 1..4) return "Health pause. Rest today. No task required."
    MyPlan.task(date, i)?.let { return it }
    val conversation = listOf(
        listOf("Greet someone warmly", "Speak clearly", "Use comfortable eye contact", "Listen without interrupting", "Ask a thoughtful question"),
        listOf("Start a conversation", "Share an opinion calmly", "Make a direct polite request", "Set a healthy boundary", "Disagree respectfully"),
        listOf("Contribute to a group", "Give a short talk", "Offer to coordinate a task", "Help resolve a disagreement respectfully")
    )[social]
    return when (i) {
        0 -> workout()
        1 -> "Kerala Plus Two · ${subjects[subject]} · ${studyGoal()} min\n${topic.ifBlank { "Current unfinished lesson" }}. " +
            "Silence recreational alerts. Recall three ideas without notes. " + listOf("Solve two textbook problems", "Prove or solve two exercises",
                "Work two textbook examples", "Trace one program by hand and test it", "Write a summary and check grammar",
                "Summarise a passage in Malayalam and check vocabulary")[subject] +
            ". Test yourself on one earlier lesson. Check errors against your text. Use a verified past paper if available. Take breaks every 15–20 min."
        2 -> "Sit comfortably for five minutes. Optional guide · breathe naturally, notice each exhale and gently return when distracted."
        3 -> conversation[(number - 1) % conversation.size] + ". Choose a safe context and respect others’ boundaries."
        4 -> listOf("Spend two minutes starting an academic task you’ve avoided.", "Name a frustration, then choose one next step.",
            "Pause before an impulse and consider its effect.", "Listen to feedback and identify one useful point.",
            "Break a difficult problem into small steps.", "After a setback, try one alternative.",
            "Notice an emotion without judging it. Choose a kind response.")[(number - 1) % 7]
        else -> "Choose a regular bedtime and put screens aside 30 minutes beforehand. Protect enough sleep."
    }
}
