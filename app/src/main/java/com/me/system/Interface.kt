package com.me.system

import android.content.SharedPreferences
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.time.LocalDate
import androidx.core.content.edit
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*

private val Ice = Color(0xFF8CD5FF)
private val Muted = Color(0xFFA4B5C5)
private val Line = Color(0xFF213544)
private val LocalAccent = staticCompositionLocalOf { Ice }
private val LocalMotion = staticCompositionLocalOf { true }

@Composable
fun SystemApp(prefs: SharedPreferences, storage: String, opened: String?) {
    var page by rememberSaveable { mutableStateOf(Destination.Quests) }
    var bright by remember { mutableStateOf(prefs.getBoolean("bright", false)) }
    var reduced by remember { mutableStateOf(prefs.getBoolean("reduced", false)) }
    var name by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    val restricted by AppWatch.restriction.collectAsState()
    LaunchedEffect(restricted) { if (restricted.isNotEmpty()) page = Destination.Quests }
    val context = LocalContext.current
    val journal = remember { context.db().journal() }
    val rows by remember { journal.watch() }.collectAsState(initial = emptyList())
    var today by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            today = LocalDate.now().toEpochDay()
            delay(15000)
        }
    }
    val day = rows.firstOrNull { it.date == today }
    LaunchedEffect(day?.date,day?.mask,day?.mode) { if (day != null) Guard(context).reconcile() }
    LaunchedEffect(rows, today, opened) {
        if (opened != null && day == null) {
            val past = journal.all()
            assign(today, past, prefs.plan())?.let { journal.add(it) }
        }
    }
    BackHandler(enabled = page.back() != null) { page.back()?.let { page = it } }

    CompositionLocalProvider(
        LocalAccent provides if (bright) Color(0xFFC9EDFF) else Ice,
        LocalMotion provides !reduced
    ) {
        MaterialTheme(colorScheme = darkColorScheme(primary = LocalAccent.current, surface = Color.Black)) {
            Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color(0xFFE9F3FF)) {
                Column(Modifier.safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val body = @Composable { target: Destination ->
                        Column(
                            Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = 22.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(target, LocalAccent.current)
                                Spacer(Modifier.width(12.dp))
                                Label("S Y S T E M")
                                Spacer(Modifier.weight(1f))
                                Label("0${target.ordinal + 1}  /  04", Muted)
                            }
                            Text(target.title, Modifier.semantics { heading() }, fontSize = 34.sp,
                                fontWeight = FontWeight.Light, letterSpacing = (-1).sp)
                            when (target) {
                                Destination.Status -> Status(name, rows)
                                Destination.Quests -> Quests(day, journal, rows, prefs)
                                Destination.History -> History(rows)
                                Destination.Settings -> {
                                    Section("Protection center") { Protection() }
                                    Section("Trusted-person authorization") { SecurityPanel("code") }
                                    Section("Recovery") { SecurityPanel("recovery") }
                                    Section("Player profile") {
                                    OutlinedTextField(name, {
                                        name = it.take(32)
                                        prefs.edit { putString("name", name) }
                                    }, Modifier.fillMaxWidth(), label = { Text("Player name") }, singleLine = true)
                                    Profile(prefs, day, journal, true)
                                    }
                                    Section("Training and study") { Profile(prefs, day, journal, false) }
                                    Section("Appearance") {
                                    Window {
                                        Toggle("Brighter accents", bright) {
                                            bright = it
                                            prefs.edit { putBoolean("bright", it) }
                                        }
                                        HorizontalDivider(color = Line)
                                        Toggle("Reduce motion", reduced) {
                                            reduced = it
                                            prefs.edit { putBoolean("reduced", it) }
                                        }
                                    }
                                    }
                                    Section("Build information") {
                                    Text("System ${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TYPE}")
                                    Text(storage, color = Muted)
                                    opened?.let { Text(it, color = Muted) }
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Crossfade(page, animationSpec = tween(if (reduced) 0 else 180), label = "Destination") { body(it) }
                    }
                    HorizontalDivider(color = Line)
                    Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().selectableGroup()) {
                        Destination.entries.forEach { item ->
                            val active = page == item
                            val tint = if (active) LocalAccent.current else Muted
                            Column(
                                Modifier.weight(1f).selectable(active, role = Role.Tab) { page = item }
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Glyph(item, tint)
                                Text(item.tab, fontSize = 13.sp, color = tint)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Glyph(item: Destination, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val scale = size.width / 24f
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            val outline = Stroke(1.5f)
            fun line(x: Int, y: Int, a: Int, b: Int) =
                drawLine(tint, Offset(x.toFloat(), y.toFloat()), Offset(a.toFloat(), b.toFloat()), 1.5f)
            when (item) {
                Destination.Status -> {
                    drawCircle(tint, 4f, Offset(12f, 7f), style = outline)
                    drawPath(Path().apply { moveTo(4f, 21f); cubicTo(4f, 10f, 20f, 10f, 20f, 21f) }, tint, style = outline)
                }
                Destination.Quests -> {
                    line(12, 2, 21, 12); line(21, 12, 12, 22)
                    line(12, 22, 3, 12); line(3, 12, 12, 2)
                    drawCircle(tint, 2f, Offset(12f, 12f))
                }
                Destination.History -> {
                    drawCircle(tint, 9f, Offset(12f, 12f), style = outline)
                    line(12, 6, 12, 12); line(12, 12, 16, 15)
                }
                Destination.Settings -> {
                    for ((x, y) in listOf(8 to 7, 16 to 17)) {
                        line(3, y, x - 3, y); line(x + 3, y, 21, y)
                        drawCircle(tint, 3f, Offset(x.toFloat(), y.toFloat()), style = outline)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Label(text: String, color: Color = LocalAccent.current) {
    Text(text, color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, letterSpacing = 1.sp)
}

@Composable
internal fun Window(content: @Composable ColumnScope.() -> Unit) {
    val tint = LocalAccent.current
    Column(Modifier.fillMaxWidth().drawBehind {
        val edge = 15.dp.toPx()
        drawRect(Line, style = Stroke(1.dp.toPx()))
        for (corner in listOf(Offset.Zero, Offset(size.width, size.height))) {
            val direction = if (corner == Offset.Zero) 1 else -1
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .12f), Color.Transparent),
                corner, edge * 4), edge * 4, corner)
            drawLine(tint, corner, corner + Offset(edge * direction, 0f), 1.dp.toPx())
            drawLine(tint, corner, corner + Offset(0f, edge * direction), 1.dp.toPx())
        }
    }.padding(18.dp), content = content)
}

@Composable
private fun Toggle(title: String, value: Boolean, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value, role = Role.Switch, onValueChange = update),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, null)
    }
}

@Composable
fun SystemNotice(title: String, message: String, visible: Boolean, dismiss: () -> Unit) {
    AnimatedVisibility(visible, enter = if (LocalMotion.current) fadeIn(tween(160)) else EnterTransition.None,
        exit = if (LocalMotion.current) fadeOut(tween(120)) else ExitTransition.None) {
        Window {
            Label(title)
            Text(message, Modifier.padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
            TextButton(onClick = dismiss) { Text("Dismiss") }
        }
    }
}

internal fun SharedPreferences.plan(): Plan {
    val date = runCatching { LocalDate.parse(getString("Exam date (YYYY-MM-DD)", "")).toEpochDay() }.getOrDefault(-1)
    return Plan(getBoolean("School day", true), getInt("Health", 0), getInt("Weak subject", -1),
        getInt("Unfinished subject", -1), getInt("Next exam", -1), date, getString("Chapter", "").orEmpty())
}

@Composable
private fun Profile(p: SharedPreferences, day: Day?, journal: Journal, player: Boolean) {
    val scope = rememberCoroutineScope()
    if (!player) {
    Text("Beginner · no equipment. Profile changes apply to the next assignment. Health pauses apply immediately.", color = Muted)
    var school by remember { mutableStateOf(p.plan().school) }
    Toggle("School day", school) { school = it; p.edit { putBoolean("School day", it) } }
    }
    for ((key, default) in listOf("Height (cm)" to "180", "Weight (kg)" to "72", "Previous max push-ups" to "3",
        "Chapter" to "", "Exam date (YYYY-MM-DD)" to "")) {
        if ((key == "Chapter" || key.startsWith("Exam")) == player) continue
        var field by remember { mutableStateOf(p.getString(key, default).orEmpty()) }
        if (key.startsWith("Exam")) {
            val c = LocalContext.current
            Action({
                val date = runCatching { LocalDate.parse(field) }.getOrDefault(LocalDate.now())
                android.app.DatePickerDialog(c, { _, y, m, d ->
                    field = LocalDate.of(y, m + 1, d).toString()
                    p.edit { putString(key, field) }
                }, date.year, date.monthValue - 1, date.dayOfMonth).show()
            }) { Text("Exam date · ${field.ifBlank { "Choose date" }}") }
            continue
        }
        OutlinedTextField(field, {
            field = it.take(60)
            p.edit { putString(key, field) }
        }, label = { Text(key) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    if (player) return
    for (key in listOf("Health", "Weak subject", "Unfinished subject", "Next exam")) {
        val health = key == "Health"
        val options = if (health) modes else subjects
        var choice by remember { mutableIntStateOf(p.getInt(key, if (health) 0 else -1)) }
        if (health) {
            Text("Health today · ${day?.let { modes[it.mode] } ?: modes[choice]}")
            Text("Rest takes effect immediately. A return to harder work starts tomorrow.", color = Muted)
            for ((index, name) in modes.withIndex()) {
                Action({
                    choice = index
                    p.edit { putInt("Health", index) }
                    if (day != null) scope.launch { journal.health(day.date, index) }
                }, enabled = index != choice) { Text(if (choice == index) "$name · selected" else name) }
            }
            continue
        }
        Action(onClick = {
            choice = if (choice == options.lastIndex) (if (health) 0 else -1) else choice + 1
            p.edit { putInt(key, choice) }
        }) { Text("$key · ${options.getOrNull(choice) ?: "None"}  ›") }
    }
}

@Composable
private fun Status(name: String, rows: List<Day>) {
    val xp = rows.sumOf { it.xp }
    val latest = rows.firstOrNull() ?: return
    Window {
        Label("PLAYER   /   RANK ${rank(xp)}")
        Text(name.trim().ifBlank { "Name not set" }, Modifier.padding(vertical = 10.dp), fontSize = 24.sp)
        Text("Level ${level(xp)}   ·   " + listOf("Initiate", "Explorer", "Adept", "Scholar", "Vanguard", "Ascendant")[xp.div(1200).coerceAtMost(5)])
        Spacer(Modifier.height(16.dp))
        Label("DAY ${latest.number}/90   ·   ${latest.phase}")
        LinearProgressIndicator(progress = { (xp % 120) / 120f }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        Text("$xp lifetime XP  ·  ${120 - xp % 120} to level up", color = Muted)
    }
    Protection(compact = true)
    Label("HABIT INDICATORS")
    Window {
        val scores = listOf("STR" to rows.count { it.strCredit() },
            "VIT" to rows.count { it.done(5) }, "MIND" to rows.sumOf { listOf(1,4).count { i -> it.credited(i) } },
            "FOCUS" to rows.count { it.credited(2) }, "DISCIPLINE" to rows.count { it.mask == 63 },
            "CHARISMA" to rows.count { it.credited(3) })
        scores.chunked(2).forEach { pair ->
            Row(Modifier.padding(vertical = 10.dp)) {
                pair.forEach { (label, count) -> Box(Modifier.weight(1f)) { Label("$label  $count") } }
            }
        }
    }
    Text("Counts of logged habits, not measures of ability or personality.", color = Muted)
}

@Composable
private fun History(rows: List<Day>) {
    Label("TIMELINE   /   NEWEST FIRST")
    val records = rows.filter { it.mask != 0 || it.review.isNotEmpty() || it.sessions.isNotEmpty() || it.reflection.isNotBlank() }
    if (records.isEmpty()) Text("No records yet", color = Muted)
    var xp = rows.sumOf { it.xp }
    records.forEach { d ->
        Window {
            Label("${LocalDate.ofEpochDay(d.date)}   /   +${d.xp} XP")
            if (level(xp) > level(xp - d.xp)) Text("Level ${level(xp)} reached")
            if (areas.indices.all { d.done(it) || d.excused(it) })
                Text(if (d.mask == 63) "Daily quest complete · +20 bonus XP" else "Recovery quest complete")
            if (d.work.isNotBlank()) Text("Sets logged · " + d.entries().joinToString(" / "))
            areas.indices.filter { d.done(it) }.forEach { i ->
                Text((if (i == 0) d.trainingTitle() else areas[i] + " · " + d.reward(i)) + "  +10 XP")
            }
            if (d.strCredit()) Text("${pushes[d.stage / 6]} · ${d.reps} reps · effort ${d.effort}/10")
            if (d.studied > 0) Text("${subjects[d.subject]} ${d.topic} · ${d.sessions.trim(',')} min")
            if (d.review.isNotEmpty()) Text(d.review, color = LocalAccent.current)
            if (d.reflection.isNotBlank()) Text(d.reflection)
        }
        xp -= d.xp
    }
}

@Composable
private fun Quests(d: Day?, dao: Journal, rows: List<Day>, p: SharedPreferences) {
    if (d == null) {
        Text(if (rows.isNotEmpty() && LocalDate.now().toEpochDay() - rows.last().date >= 90) "90 days complete. Your records remain in History."
            else "Waiting for today's record. Check storage and device date if this persists.")
        return
    }
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(d.date) { mutableIntStateOf(-1) }
    val c = LocalContext.current
    val guard = remember { Guard(c) }
    var notice by remember(d.date) { mutableStateOf(if (p.getLong("assigned", -1) != d.date)
        "Day ${d.number} assigned · ${d.phase}" else "") }
    LaunchedEffect(d.date) { p.edit { putLong("assigned", d.date) } }
    var accepted by remember(d.date) { mutableStateOf(p.getLong("accepted", -1) == d.date || d.mask != 0 || d.work.isNotEmpty()) }
    var status by remember(d) { mutableStateOf(guard.entertainment(d, rows)) }
    LaunchedEffect(d) {
        while (isActive) {
            status = guard.entertainment(d, rows)
            if (guard.exhausted && p.getLong("expired", -1) != d.date) {
                notice = "Entertainment allowance exhausted"
                p.edit { putLong("expired", d.date) }
            }
            delay(5000)
        }
    }
    fun open(i: Int) {
        p.edit { putLong("accepted", d.date) }
        accepted = true
        notice = ""
        selected = i
    }
    val next = areas.indices.firstOrNull { !d.done(it) && !d.excused(it) }
    var showReview by remember(d.date) { mutableStateOf(d.review.isNotEmpty() && p.getLong("seen", -1) != d.date) }
    val blocked by AppWatch.restriction.collectAsState()
    if (blocked.isNotEmpty()) SystemNotice("ACCESS RESTRICTED",
        "$blocked  ·  Daytime objectives ${(0..4).count { d.done(it) || d.excused(it) }}/5",true) {
        AppWatch.restriction.value = ""
    }
    if (d.review.isNotEmpty()) SystemNotice("Weekly Evolution · training adjustment", d.review, showReview) {
        showReview = false
        p.edit { putLong("seen", d.date) }; notice = "Evaluation saved in History"
    }
    if (notice.isNotEmpty()) SystemNotice("System", notice, true) { notice = "" }
    val required = areas.indices.count { !d.excused(it) }
    Label("DAY ${d.number} / 90    •    ${d.mask.countOneBits()}/$required    •    ${d.xp} XP")
    LaunchedEffect(d.mode) { if (selected >= 0 && d.excused(selected)) selected = -1 }
    if (selected < 0) {
        Text(status)
        if (next != null) Action({ open(next) }, Modifier.fillMaxWidth()) {
            Text(if (accepted) "Continue Quest" else "Accept Quest")
        } else Label("QUEST COMPLETE")
    }
    if (selected >= 0 && !d.done(selected) && !d.excused(selected)) {
        BackHandler { selected = -1 }
        val i = selected
        key(d.date, i, d.mode) {
            Objective(d, i, dao, { selected = -1 }) { result ->
                scope.launch {
                    if (LocalDate.now().toEpochDay() == d.date && dao.finish(result, i)) {
                        val before = rows.sumOf { it.xp }
                        val gain = if (d.mask.countOneBits() == 5) 30 else 10
                        notice = progressMessage(before, gain, d.mask.countOneBits() + 1 == required)
                        selected = -1
                    }
                }
            }
        }
    } else {
        Objectives(d, ::open)
        Text("10 XP per logged objective" + if (required == 6) " · All six +20 XP and DISCIPLINE +1" else " · Excused work earns no XP", color = Muted)
        Text("Bedtime is separate from daytime access.", color = Muted)
        var note by remember(d.date) { mutableStateOf(d.reflection) }
        OutlinedTextField(note, { note = it.take(400) }, label = { Text("Evening reflection · optional") })
        TextButton({ scope.launch { dao.note(d.date, note); notice = "Reflection saved" } }) { Text("Save reflection") }
    }
}

@Composable
private fun Objective(d: Day, i: Int, dao: Journal, close: () -> Unit, finish: (Day) -> Unit) {
    val scope = rememberCoroutineScope()
    var record by remember(d) { mutableStateOf(d) }
    var allowed = true
    Window {
        Label(areas[i].uppercase())
        if (i == 0 && d.sequence().isNotEmpty()) {
            Guide(d, dao) { scope.launch { dao.health(d.date, 3); close() } }
            allowed = d.entries().size == d.sequence().size
            if (!allowed) {
                TextButton(close) { Text("All objectives") }
                return@Window
            }
        } else Text(d.mission(i), Modifier.padding(vertical = 14.dp), lineHeight = 23.sp)
        if (i == 0 && d.strength) {
            val minimum = d.entries().drop(1).take(2).minOrNull() ?: 0
            if (d.entries().drop(1).none { it > 0 }) Text("No strength work logged. Use the rest option above.", color = Muted)
            Text("Lower push-up set · $minimum. Rate your actual effort.", color = Muted)
            Step("Effort / 10", record.effort, 10) { record = record.copy(effort = it) }
            Step("Reps left", record.reserve, 10) { record = record.copy(reserve = it) }
            Toggle("Clean form at assigned angle", record.clean) { record = record.copy(clean = it) }
            Toggle("Recovered and pain-free", record.rested) { record = record.copy(rested = it) }
            allowed = record.effort > 0 && d.entries().drop(1).any { it > 0 }
        }
        if (i == 3 && d.mode < 2) Toggle("Felt confident", record.confident) { record = record.copy(confident = it) }
        if (i == 1 && d.studyGoal() > 0) {
            Clock("Focus", minOf(20, d.studyGoal()) * 60)
            var minutes by remember { mutableIntStateOf(10) }
            Step("Minutes", minutes, 60) { minutes = it }
            Action({ scope.launch { dao.session(d.date, "$minutes,") } }, enabled = minutes > 0) { Text("Log study session") }
            Text("${d.studied} / ${d.studyGoal()} min logged")
            allowed = d.studied >= d.studyGoal()
        }
        if (i == 2 && d.mode < 2) {
            Clock("Meditation", 300)
            Text("You can also log practice completed offline.", color = Muted)
        }
        Action({ finish(if (i == 0 && d.strength) record.copy(reps = d.entries().drop(1).take(2).minOrNull() ?: 0) else record) }, enabled = allowed) { Text(if (d.mode >= 2 && i < 5) "Confirm rest" else "Complete objective") }
        TextButton(close) { Text("All objectives") }
    }
}

@Composable
internal fun Step(label: String, value: Int, max: Int, change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label  $value", Modifier.weight(1f))
        TextButton({ change(value - 1) }, enabled = value > 0) { Text("−") }
        TextButton({ change(value + 1) }, enabled = value < max) { Text("+") }
    }
}
