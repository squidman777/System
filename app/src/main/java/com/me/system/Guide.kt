package com.me.system

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*

@Composable
fun Clock(label: String, length: Int, auto: Boolean = false) {
    var left by rememberSaveable(length) { mutableIntStateOf(length) }
    var until by rememberSaveable(length) {
        mutableLongStateOf(if (auto) SystemClock.elapsedRealtime() + length * 1000L else 0L)
    }
    LaunchedEffect(until) {
        while (until > 0 && left > 0) {
            left = ((until - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceIn(0, length)
            delay(250)
        }
    }
    Text("$label  %02d:%02d".format(left / 60, left % 60), fontSize = 19.sp)
    TextButton({
        if (left == 0) { left = length; until = 0L }
        else until = if (until > 0) 0L else SystemClock.elapsedRealtime() + left * 1000L
    }) { Text(if (left == 0) "Reset" else if (until > 0) "Pause" else "Start timer") }
}

@Composable
fun Guide(day: Day, dao: Journal, pause: () -> Unit) {
    val scope = rememberCoroutineScope()
    val logged = day.entries()
    val current = logged.size
    val moves = day.sequence()
    val move = moves.getOrNull(current)
    Text("Stop for pain. Rest 90–120 seconds between sets. No make-up exercise.", fontSize = 14.sp)
    TextButton(pause) { Text("Pain or illness · switch to rest") }
    if (move == null) return
    key(current) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        if (day.strength && current > 1) Clock("Rest", 90, true)
        Label("STEP ${current + 1} / ${moves.size}")
        Text(move.name, fontSize = 23.sp)
        Text("Set ${moves.take(current).count { it == move } + 1}/${move.rounds} · ${move.goal} ${move.unit}")
        Text(move.cue, Modifier.padding(vertical = 12.dp))
        if (move.unit.startsWith("sec") || move.unit == "min")
            Clock("Practice", move.goal * if (move.unit == "min") 60 else 1)
        Step("Actual ${move.unit}", count, move.goal) { count = it }
        TextButton({ count = move.goal }) { Text("I completed all ${move.goal} ${move.unit}") }
        Action({ scope.launch { dao.logSet(day.date, current, count) } },
            enabled = count > 0 || day.strength && current > 0) {
            Text(if (count == 0) "Skip set · log zero" else "Log set  /  Next")
        }
    }
}

@Composable
private fun LineItem(title: String, value: String, enabled: Boolean, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, onClick = open)
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1.8f).padding(end = 6.dp), fontSize = 15.sp, lineHeight = 20.sp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Label(value) }
    }
}

@Composable
fun Objectives(d: Day, select: (Int) -> Unit) {
    Window {
        Label("QUEST INFORMATION")
        Text(d.phase + "  /  " + when {
            d.mode > 0 -> modes[d.mode]
            d.strength -> if (d.routine == 2) "Workout B" else "Workout A"
            d.moves().isEmpty() -> "Restore"
            else -> "Move freely"
        }, Modifier.padding(vertical = 10.dp), fontSize = 21.sp)
        val moves = d.moves()
        val entries = d.entries()
        var offset = 0
        if (moves.isEmpty() || d.done(0) && entries.isEmpty()) {
            LineItem(d.trainingTitle(), if (d.done(0)) "DONE" else "[0/1]", !d.done(0)) { select(0) }
        } else {
            Label(if (d.done(0)) "LOGGED  /  ${d.reward(0)}" else "PHYSICAL  /  ${d.reward(0)}")
            moves.forEach { move ->
                val total = entries.drop(offset).take(move.rounds).sum()
                val sets = if (move.rounds > 1) " · ${move.rounds} × ${move.goal}" else ""
                LineItem(move.name + sets, "[$total/${move.goal * move.rounds}] ${move.unit}", !d.done(0)) { select(0) }
                offset += move.rounds
            }
        }
        for (i in 1..5) {
            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = .2f))
            val title = when {
                d.excused(i) -> areas[i] + " · health pause"
                d.done(i) && !d.credited(i) -> areas[i] + " · prior rest log"
                d.done(i) -> if (i == 1) "${subjects[d.subject]} · ${d.studied} min logged" else areas[i]
                i == 1 -> subjects[d.subject] + " · " + d.topic.ifBlank { "current lesson" } +
                    "\nRecall 3 ideas. " + d.mission(1).substringAfter("without notes. ").substringBefore(". Test")
                i == 2 -> "Meditate · return to your breath"
                i == 5 -> "Wind down · screens off 30 min before bed"
                else -> d.mission(i)
            }
            val value = when {
                d.excused(i) -> "EXCUSED"
                d.done(i) -> "DONE"
                i == 1 -> "[${d.studied}/${d.studyGoal()}] min"
                i == 2 -> "[0/5] min"
                else -> "[0/1]"
            }
            LineItem(title, value, !d.done(i) && !d.excused(i)) { select(i) }
            if (!d.excused(i)) Label("${d.reward(i)}  ·  10 XP")
        }
    }
}
