package com.me.system

data class Move(val name: String, val goal: Int, val unit: String, val cue: String, val rounds: Int = 2)

fun Day.moves(): List<Move> = when {
    mode > 0 || (number - 1) % 7 >= 5 -> emptyList()
    MyPlan.moves(date).isNotEmpty() -> MyPlan.moves(date)
    !strength -> listOf(
        Move("Easy walk", 15, "min", "Walk at a pace that lets you talk.", 1),
        Move("Gentle mobility", 2, "min", "Roll shoulders and circle ankles slowly within comfort.", 1))
    else -> listOf(
        Move("Warm-up", 5, "min", "March gently, circle arms and rehearse shallow squats.", 1),
        Move("${pushes[stage / 6].replaceFirstChar { it.uppercase() }} push-ups", target, "reps",
            "Use a fixed support. Keep your body straight, elbows angled back. Lower slowly. Leave two reps in reserve."),
    ) + if (routine == 2) listOf(
        Move("Pause squats", 6, "reps", "Sit back over both feet. Pause one breath at a comfortable depth. Use wall support."),
        Move("Supported split squats", 4, "per side", "Use wall support. Stagger feet, bend both knees a little. Log the lower side."),
        Move("Hip hinge", 8, "reps", "Soft knees, slide hips back with neutral spine. Stand by squeezing glutes."),
        Move("Knee side plank", 8, "sec per side", "Elbow under shoulder, knees bent. Lift hips, breathe. Repeat on other side."),
        Move("Bird dogs", 4, "per side", "On hands and knees slide opposite hand and foot away. Keep pelvis level."),
        Move("Prone pull-downs", 6, "reps", "Face down, neck neutral. Draw arms from overhead to ribs without arching. Shorten reach if needed.")
    ) else listOf(
        Move("Squats", 8, "reps", "Sit back, feet flat. Keep knees tracking over toes. Use comfortable depth."),
        Move("Supported lunges", 4, "per side", "Hold stable support. Step back and lower gently. Log the lower side."),
        Move("Glute bridges", 8, "reps", "Lie on your back with knees bent. Lift hips without arching."),
        Move("Plank", 10, "sec", "Elbows below shoulders. Brace gently and breathe. Use knees if needed."),
        Move("Dead bugs", 4, "per side", "Lie on your back. Lower opposite arm and leg slowly, keeping back steady."),
        Move("Prone W raises", 6, "reps", "Lie face down. Draw elbows into a W, gently lift hands and keep neck neutral."))
}

fun Day.sequence() = moves().flatMap { m -> List(m.rounds) { m } }
fun Day.entries() = work.split(',').mapNotNull { it.toIntOrNull() }
fun Day.fullVolume() = sequence().map { it.goal } == entries()
fun Day.studyGoal() = if (mode >= 2 && !done(1)) 0 else minutes.takeIf { it > 0 } ?: 10
fun Day.excused(i: Int) = !done(i) && mode >= 2 && i in 1..4
fun Day.daytimeDone() = (0..4).all { done(it) || excused(it) }
fun Day.creditMask(): Int {
    if (performed >= 0) return performed
    // RC1 recorded rest confirmations as completions. Require evidence before assigning credit.
    val academic = if (mode < 2) mask else mask and (32 or if (studied > 0) 2 else 0)
    return if (done(0) && (strength && reps > 0 || reps > 0 && effort > 0 && (number-1)%7 in listOf(0,2,4)))
        academic or 1 else academic and 1.inv()
}
fun Day.strCredit() = done(0) && creditMask() and 1 != 0 && (reps > 0 || entries().drop(1).any { it > 0 }) &&
    (number - 1) % 7 in listOf(0,2,4) && effort > 0
fun Day.credited(i: Int) = creditMask() and (1 shl i) != 0
fun Day.pause(next: Int) = copy(mode = next, performed = creditMask(),
    minutes = if (done(1)) minutes else if (next >= 2) 0 else minOf(studyGoal(), 10))
fun Day.trainingTitle() = when {
    strCredit() -> "Strength session · STR +1"
    done(0) && effort > 0 -> "Training logged · no confirmed STR"
    mode > 0 || (number-1)%7 >= 5 -> "Recovery · rest without pain"
    strength -> "Strength circuit"
    else -> "Walking & mobility"
}
fun Day.reward(i: Int): String = when {
    excused(i) -> "Excused · no XP"
    i == 0 -> if (strCredit() || !done(0) && strength) "STR" else "Recovery / activity"
    done(i) && !credited(i) -> "No attribute"
    else -> listOf("", "MIND", "FOCUS", "CHARISMA", "MIND", "VIT")[i]
}
fun progressMessage(before: Int, gain: Int, complete: Boolean): String = buildList {
    add(if (complete) "Quest complete" else "Objective logged")
    add("+$gain XP")
    if (level(before + gain) > level(before)) add("Level ${level(before + gain)}")
    if (rank(before + gain) != rank(before)) add("Rank ${rank(before + gain)}")
}.joinToString("  ·  ")
