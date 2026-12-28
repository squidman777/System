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
        if (guard.adminInterrupted) Text("Protection interrupted · administrator removed")
        Text("Protection  /  ${report["Adult website filtering"] ?: "Checking…"}")
        return
    }
    Text("ABSOLUTE LOCK",color = MaterialTheme.colorScheme.primary)
    report.filterKeys { it in setOf("Adult website filtering","Entertainment","VPN","App limits","Alerts","Trusted person","Device Administrator","Device Owner","Strict mode","Policy integrity") }
        .forEach { (k,v) -> Text("$k  /  $v") }
    Action({ refresh++; FilterVpn.ensure(c,true) }) { Text("Verify protection") }
    if (!guard.owner && BuildConfig.BUILD_TYPE != "trial")
        Section("Administrator and VPN") { SecurityPanel("legacy") }
    Section("Configure protection") { SecurityPanel("policies") }
    Section("Android policy details") {
        report.forEach { (k,v) -> Text("$k  /  $v") }
        Text("Check chrome://policy in managed Chrome. YouTube app settings are separate.")
    }
    SecurityPanel("recovery")
}
