package com.me.system

enum class Destination(val title: String, val tab: String) {
    Status("Status", "Status"),
    Quests("Daily Quests", "Quests"),
    History("History", "History"),
    Settings("Settings", "Settings");

    fun back(): Destination? = if (this == Quests) null else Quests
}
