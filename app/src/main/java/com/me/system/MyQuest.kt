package com.me.system

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The person's own daily quest. Off until switched on in Settings. */
object MyQuest {
    private var start = Long.MAX_VALUE
    private var end = Long.MAX_VALUE
    fun load(p: SharedPreferences) {
        start = p.getLong("qStart", Long.MAX_VALUE); end = p.getLong("qEnd", Long.MAX_VALUE)
    }
    fun active(date: Long) = date >= start && date < end
    fun use(p: SharedPreferences, on: Boolean) {
        val today = LocalDate.now().toEpochDay()
        p.edit { if (on) { if (!active(today)) putLong("qStart", today); remove("qEnd") } else putLong("qEnd", today + 1) }
        load(p)
    }
}

private class Exercise(val id: String, val name: String, val sets: Int, val goal: Int, val unit: String)
private class Block(val id: String, val name: String, val minutes: Int)

@Composable
private fun Panel(title: String, done: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF0A1218), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (done) "$title  ✓" else title, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
        content()
    }
}

@Composable
private fun Item(title: String, detail: String, button: String, enabled: Boolean, tap: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(detail, color = Color.Gray, fontSize = 12.sp) }
        OutlinedButton(tap, enabled = enabled) { Text(button) }
    }
}

@Composable
fun MyQuestScreen(d: Day, dao: Journal, p: SharedPreferences, status: String) {
    val scope = rememberCoroutineScope()
    var changed by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    changed.let { }
    val key = "q${d.date}_"
    // Overload level is fixed for the day: one step per two completed workouts.
    val level = remember(d.date) {
        if (!p.contains(key + "level")) p.edit { putInt(key + "level", (p.getInt("workouts", 0) / 2).coerceAtMost(20)) }
        p.getInt(key + "level", 0)
    }
    val exercises = if (!d.strength) emptyList() else listOf(
        Exercise("push", "Push-ups", 3, 5 + level, "reps"), Exercise("squat", "Squats", 3, 10 + level, "reps"),
        Exercise("plank", "Plank", 3, 30 + 5 * level, "sec"), Exercise("pull", "Pull-ups", 3, 3 + level, "reps"),
        Exercise("rope", "Skipping rope", 5, 100 + 5 * level, "skips"))
    val homework = p.getInt(key + "hwMin", 30)
    val study = listOf(Block("phy", "Physics", 60), Block("che", "Chemistry", 60), Block("mat", "Maths", 60))
    val meditate = Block("med", "Meditation", 10)
    val work = Block("hw", "Homework", homework)
    fun sets(x: Exercise) = p.getInt(key + x.id, 0)
    fun finished(b: Block) = p.getBoolean(key + b.id, false)
    val trained = exercises.all { sets(it) >= it.sets }
    val studied = study.all { finished(it) }
    fun save() {
        changed++
        val train = exercises.isNotEmpty() && exercises.all { sets(it) >= it.sets }
        val learn = study.all { finished(it) }
        val all = (exercises.isEmpty() || train) && learn && finished(meditate) && finished(work)
        val bits = if (all) 63 else (if (train) 1 else 0) or (if (learn) 2 else 0) or
            (if (finished(meditate)) 4 else 0) or (if (finished(work)) 8 else 0)
        if (train && !p.getBoolean(key + "counted", false))
            p.edit { putBoolean(key + "counted", true); putInt("workouts", p.getInt("workouts", 0) + 1) }
        if (bits != 0 && LocalDate.now().toEpochDay() == d.date) scope.launch { dao.mine(d.date, bits, train) }
    }
    val running = p.getString("timer", "").orEmpty()
    @Composable fun timed(b: Block) {
        val id = key + b.id
        val left = b.minutes * 60L - (now - p.getLong("timerStart", now)) / 1000
        when {
            finished(b) -> Item(b.name, "${b.minutes} min", "Done", false) {}
            running != id -> Item(b.name, "${b.minutes} min", "Start", !running.startsWith(key)) {
                p.edit { putString("timer", id); putLong("timerStart", System.currentTimeMillis()) }; changed++
            }
            left > 0 -> Item(b.name, "${left / 60} min ${left % 60} s left", "Cancel", true) {
                p.edit { remove("timer") }; changed++
            }
            else -> Item(b.name, "Time complete", "Finish", true) {
                p.edit { remove("timer"); putBoolean(id, true) }; save()
            }
        }
    }
    Text("DAY ${d.number} / 90  •  ${d.xp} XP", color = MaterialTheme.colorScheme.primary)
    Text(status, color = Color.Gray)
    if (exercises.isNotEmpty()) Panel("WORKOUT", trained) {
        exercises.forEach { x ->
            val n = sets(x)
            Item(x.name, "${x.sets} × ${x.goal} ${x.unit}", "$n/${x.sets}", n < x.sets) {
                p.edit { putInt(key + x.id, n + 1) }; save()
            }
        }
        Text("Tap once after each full set. Stop if anything hurts.", color = Color.Gray, fontSize = 12.sp)
    } else Panel("REST FROM WORKOUT", true) { Text("No workout today.") }
    Panel("STUDY", studied) { study.forEach { timed(it) } }
    Panel("MEDITATION", finished(meditate)) { timed(meditate) }
    Panel("HOMEWORK", finished(work)) {
        if (!finished(work) && running != key + "hw") Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today: $homework min", Modifier.weight(1f))
            for (step in listOf(-15, 15)) TextButton({
                p.edit { putInt(key + "hwMin", (homework + step).coerceIn(15, 240)) }; changed++
            }) { Text(if (step < 0) "−15" else "+15") }
        }
        timed(work)
    }
}
