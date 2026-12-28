package com.me.system

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import java.time.LocalDate

/** The person's own exercises and tasks. Saved changes start the next day. */
object MyPlan {
    private var active = ""
    private var next = ""
    private var from = Long.MAX_VALUE
    private var since = Long.MAX_VALUE
    fun load(p: SharedPreferences) {
        active = p.getString("myActive", "").orEmpty(); next = p.getString("myNext", "").orEmpty()
        from = p.getLong("myFrom", Long.MAX_VALUE); since = p.getLong("mySince", Long.MAX_VALUE)
    }
    private fun text(date: Long) = if (date >= from) next else if (date >= since) active else ""
    fun latest() = if (from == Long.MAX_VALUE) active else next
    fun save(p: SharedPreferences, plan: String) {
        val today = LocalDate.now().toEpochDay()
        if (today >= from) { active = next; since = from }
        next = plan; from = today + 1
        p.edit { putString("myActive", active); putString("myNext", next); putLong("myFrom", from); putLong("mySince", since) }
    }
    /** Workout lines look like: Push-ups, 3, 10 */
    fun parse(line: String): Move? {
        val x = line.split(',').map { it.trim() }
        val sets = x.getOrNull(1)?.toIntOrNull() ?: return null
        val reps = x.getOrNull(2)?.toIntOrNull() ?: return null
        if (x[0].isEmpty() || sets !in 1..10 || reps !in 1..200) return null
        return Move(x[0], reps, "reps", "Your exercise. Stop if it hurts.", sets)
    }
    /** A warm-up stays first; the progression code treats the first entry as one. */
    fun moves(date: Long): List<Move> {
        val own = text(date).lines().filterNot { it.startsWith("#") }.mapNotNull { parse(it) }
        return if (own.isEmpty()) own else
            listOf(Move("Warm-up", 5, "min", "March gently and circle your arms.", 1)) + own
    }
    fun task(date: Long, i: Int) = text(date).lines()
        .firstOrNull { it.startsWith("#$i ") }?.substringAfter(' ')?.ifBlank { null }
}

@Composable
private fun PlanEditor(p: SharedPreferences) {
    val saved = remember { MyPlan.latest().lines() }
    var workout by remember { mutableStateOf(saved.filterNot { it.startsWith("#") }.joinToString("\n")) }
    val tasks = remember { mutableStateListOf(*Array(4) { i ->
        saved.firstOrNull { it.startsWith("#${i + 1} ") }?.substringAfter(' ').orEmpty() }) }
    var note by remember { mutableStateOf("") }
    Text("One exercise per line: name, sets, reps", color = Color.Gray)
    OutlinedTextField(workout, { workout = it.take(1000) }, Modifier.fillMaxWidth(),
        placeholder = { Text("Push-ups, 3, 8\nSquats, 3, 12") }, minLines = 4)
    listOf("Study task", "Meditation task", "Communication task", "Resilience task").forEachIndexed { i, label ->
        OutlinedTextField(tasks[i], { tasks[i] = it.replace("\n", " ").take(120) }, Modifier.fillMaxWidth(), label = { Text(label) })
    }
    Action({
        val bad = workout.lines().filter { it.isNotBlank() && MyPlan.parse(it) == null }
        note = if (bad.isNotEmpty()) "Check this line: ${bad.first()}" else {
            MyPlan.save(p, (workout.lines().filter { it.isNotBlank() } +
                tasks.mapIndexed { i, t -> "#${i + 1} $t" }).joinToString("\n"))
            "Saved. Starts tomorrow."
        }
    }, Modifier.fillMaxWidth()) { Text("Save my plan") }
    Text(note)
    Text("Blank fields keep the built-in quest. Two weekly rest days and health modes still apply.", color = Color.Gray)
}

@Composable
fun SettingsScreen(prefs: SharedPreferences, day: Day?, journal: Journal, storage: String, opened: String?,
                   name: String, rename: (String) -> Unit, bright: Boolean, setBright: (Boolean) -> Unit,
                   reduced: Boolean, setReduced: (Boolean) -> Unit) {
    var page by rememberSaveable { mutableStateOf("") }
    val c = LocalContext.current
    val items = listOf("My plan" to "Your workouts and tasks", "Protection" to "Filtering, limits and locks",
        "Trusted person" to "Administrator code", "Profile" to "Name and body",
        "Training and study" to "Subjects, health, school days", "Appearance" to "Accents and motion",
        "Recovery" to "Authorized removal", "About" to "Version and storage")
    if (page.isEmpty()) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF0A1218), RoundedCornerShape(18.dp))) {
            items.forEachIndexed { i, (title, hint) ->
                Row(Modifier.fillMaxWidth().clickable { page = title }.padding(18.dp, 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 17.sp)
                        Text(hint, fontSize = 12.sp, color = Color.Gray)
                    }
                    Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                }
                if (i < items.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = Color(0xFF172733))
            }
        }
        return
    }
    BackHandler { page = "" }
    TextButton({ page = "" }) { Text("‹  $page") }
    when (page) {
        "My plan" -> PlanEditor(c.getSharedPreferences("appearance", 0))
        "Protection" -> Protection()
        "Trusted person" -> SecurityPanel("code")
        "Recovery" -> SecurityPanel("recovery")
        "Profile" -> {
            OutlinedTextField(name, rename, Modifier.fillMaxWidth(), label = { Text("Player name") }, singleLine = true)
            Profile(prefs, day, journal, true)
        }
        "Training and study" -> Profile(prefs, day, journal, false)
        "Appearance" -> {
            Toggle("Brighter accents", bright, setBright)
            Toggle("Reduce motion", reduced, setReduced)
        }
        else -> {
            Text("System ${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TYPE}")
            Text(storage, color = Color.Gray)
            opened?.let { Text(it, color = Color.Gray) }
        }
    }
}
