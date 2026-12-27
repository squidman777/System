package com.me.system

import android.content.SharedPreferences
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
                                Destination.Status -> Status(name)
                                Destination.Quests -> Quests()
                                Destination.History -> History()
                                Destination.Settings -> {
                                    OutlinedTextField(name, {
                                        name = it.take(32)
                                        prefs.edit { putString("name", name) }
                                    }, Modifier.fillMaxWidth(), label = { Text("Player name") }, singleLine = true)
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
                                    Label("FUTURE FEATURES")
                                    Text("Unavailable in this version", color = Muted)
                                    Window {
                                        listOf("Trusted-person authorization", "Entertainment restrictions",
                                            "Adult-content protection", "Strict mode", "Authorized recovery").forEach {
                                            Text(it, Modifier.padding(vertical = 9.dp))
                                        }
                                    }
                                    Text(storage, color = Muted)
                                    opened?.let { Text(it, color = Muted) }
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
private fun Label(text: String, color: Color = LocalAccent.current) {
    Text(text, color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, letterSpacing = 1.sp)
}

@Composable
private fun Window(content: @Composable ColumnScope.() -> Unit) {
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
private fun Quests() {
    Window {
        Label("DAILY OBJECTIVES")
        Text("Awaiting assignment", Modifier.padding(top = 8.dp, bottom = 14.dp), fontSize = 21.sp)
        listOf("Physical development", "Academic development", "Mental development",
            "Charisma development", "Discipline and recovery").forEachIndexed { index, area ->
            HorizontalDivider(color = Line)
            Row(Modifier.padding(vertical = 16.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically) {
                Label("0${index + 1}")
                Text(area, Modifier.weight(1f).padding(horizontal = 12.dp))
                Label("—", Muted)
            }
        }
        HorizontalDivider(color = Line)
        Text("—   Progress unavailable", Modifier.padding(top = 14.dp), color = Muted, fontSize = 14.sp)
    }
    Button(onClick = {}, enabled = false, shape = RoundedCornerShape(4.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        colors = ButtonDefaults.buttonColors(disabledContainerColor = Line, disabledContentColor = Color(0xFFB2CADA))) {
        Text("Begin Quest", letterSpacing = 1.sp)
    }
    Text("Quest assignments and tracking are coming in a later version.", color = Muted)
}

@Composable
private fun Status(name: String) {
    Window {
        Label("PLAYER")
        Text(name.trim().ifBlank { "Name not set" }, Modifier.padding(vertical = 8.dp), fontSize = 23.sp)
        Text("Title  —", color = Muted)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("LEVEL —"); Label("RANK —"); Label("DAY —/90")
        }
        Spacer(Modifier.height(18.dp))
        Label("XP  —", Muted)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).background(Line))
    }
    Label("ATTRIBUTES")
    Window {
        listOf("STR", "VIT", "MIND", "FOCUS", "DISCIPLINE", "CHARISMA").chunked(2).forEach { pair ->
            Row(Modifier.padding(vertical = 10.dp)) {
                pair.forEach { stat ->
                    Box(Modifier.weight(1f)) { Label("$stat  —") }
                }
            }
        }
    }
    Text("Journey not started. Dashes mark unavailable values. Attributes will reflect habits only.", color = Muted)
}

@Composable
private fun History() {
    Label("TIMELINE   /   NEWEST FIRST")
    Window {
        Glyph(Destination.History, LocalAccent.current)
        Text("No records yet", Modifier.padding(vertical = 14.dp), fontSize = 22.sp)
        Text("Completed quests, level increases and weekly evaluations will appear here, along with training improvements and academic progress.",
            color = Muted, lineHeight = 24.sp)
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
