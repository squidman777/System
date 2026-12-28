package com.me.system

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
fun Action(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
           content: @Composable RowScope.() -> Unit) {
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(3.dp),
        content = content)
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton({ open = !open }, Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = RoundedCornerShape(2.dp)) {
            Text(title, Modifier.weight(1f))
            Text(if (open) "−" else "+")
        }
        if (open) content()
    }
}

@Composable
fun Protection(compact: Boolean = false) {
    val c = LocalContext.current
    val guard = remember { Guard(c) }
    var report by remember { mutableStateOf<Map<String,String>>(emptyMap()) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        do {
            report = withContext(Dispatchers.IO) { guard.report() }
            delay(15000)
        } while (isActive)
    }
    if (compact) {
        Text("Protection  /  ${report["Adult website filtering"] ?: "Checking…"}")
        return
    }
    Text("Live Android readback · domain filtering only. No image classification or HTTPS inspection.")
    report.forEach { (name, state) ->
        Column {
            Text(name)
            Text(state, color = MaterialTheme.colorScheme.primary)
        }
    }
    Action({ refresh++ }) { Text("Refresh readback") }
    if (!guard.available) {
        Text("Manual setup · Android Settings → Connection & sharing → Private DNS → provider hostname. Save one host and refresh. Android lets the user change this without a code on unmanaged phones.")
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text("Family · stricter\n$FAMILY\n\nAdult · requested hostname\n$ADULT")
        }
        Action({ c.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }) { Text("Open network settings") }
    }
    Text("Check the selected provider on its official test page. Confirm policies in chrome://policy. The YouTube app has separate controls.")
    SecurityPanel("policies")
}
