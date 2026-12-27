package com.me.system

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var status by remember { mutableIntStateOf(R.string.loading) }
            var date by remember { mutableStateOf<LocalDate?>(null) }
            LaunchedEffect(Unit) {
                try {
                    date = withContext(Dispatchers.IO) {
                        val db = Room.databaseBuilder(
                            applicationContext, SystemDatabase::class.java, "system.db"
                        ).build()
                        try {
                            firstOpened(db.installation(), LocalDate.now())
                        } finally {
                            db.close()
                        }
                    }
                    status = R.string.ready
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    status = R.string.failed
                }
            }
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(status), color = Color(0xFF89C5FF))
                        date?.let {
                            val formatted = it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                            Text(stringResource(R.string.started, formatted))
                        }
                    }
                }
            }
        }
    }
}
