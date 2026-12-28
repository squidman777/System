package com.me.system

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private lateinit var database: SystemDatabase

fun android.content.Context.db(): SystemDatabase = synchronized(SystemDatabase::class.java) {
    if (!::database.isInitialized) database = Room.databaseBuilder(
        applicationContext, SystemDatabase::class.java, "system.db").build()
    database
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MyPlan.load(getSharedPreferences("appearance", MODE_PRIVATE))
        setContent {
            LaunchedEffect(Unit) { Guard(this@MainActivity).reconcile() }
            var status by remember { mutableIntStateOf(R.string.loading) }
            var date by remember { mutableStateOf<LocalDate?>(null) }
            LaunchedEffect(Unit) {
                try {
                    date = withContext(Dispatchers.IO) {
                        firstOpened(db().installation(), LocalDate.now())
                    }
                    status = R.string.ready
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    status = R.string.failed
                }
            }
            SystemApp(getSharedPreferences("appearance", MODE_PRIVATE), stringResource(status),
                date?.let { stringResource(R.string.started, it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) })
        }
    }
}
