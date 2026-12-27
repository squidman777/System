package com.me.system

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SecurityPanel() {
    val c = LocalContext.current
    val guard = remember { Guard(c) }
    var expanded by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(guard.message) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(operation: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { result = operation() }
            catch (_: Exception) { result = "Operation incomplete. Check device settings." }
            finally { busy = false }
        }
    }
    if (guard.available && guard.selected.any { it in games }) {
        Text("One shared 30-minute window. Time runs even while away. Reboot or clock changes end it.")
        Button({ run { guard.begin() } }, enabled = !busy) { Text("Start entertainment window") }
    }
    OutlinedButton({ expanded = !expanded }, enabled = !busy) { Text("Trusted person & recovery") }
    if (result.isNotEmpty()) Text(result)
    if (!expanded) return
    DisposableEffect(c) {
        val window = (c as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    var code by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val setup = !guard.configured
    if (setup) Text("Have a trusted person choose 10–128 characters. Keep a private backup. There is no reset code.")
    @Composable fun secret(label: String, value: String, change: (String) -> Unit) {
        OutlinedTextField(value, { change(it.take(128)) }, Modifier.fillMaxWidth(), enabled = !busy,
            label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
    }
    secret("Trusted-person code", code) { code = it }
    if (setup) secret("Repeat code", confirm) { confirm = it }
    var choices by remember { mutableStateOf(guard.selected) }
    var family by remember { mutableStateOf(guard.family) }
    var consent by remember { mutableStateOf(false) }
    var drill by remember { mutableStateOf(false) }
    var strict by remember { mutableStateOf(false) }
    @Composable fun action(title: String, key: String, agreed: Boolean = true) {
        Button({
            val input = code.toCharArray()
            code = ""
            confirm = ""
            run {
                val answer = if (key == "setup") guard.setup(input)
                    else guard.request(input, key, choices, family, agreed)
                expanded = false
                answer
            }
        }, enabled = !busy && code.isNotEmpty() && agreed) { Text(title) }
    }
    if (setup) {
        action("Save code", "setup", code == confirm && code.length >= 10)
        return
    }
    action("Verify code", "check")
    if (!guard.available) {
        Text("Policies require a personally signed release or development Device Owner build. No provisioning from this screen.")
        return
    }
    action("Emergency unlock · remove all policies", "recover")
    Text("Select only nonessential Play installs. Never select a school, communication or recovery tool. Other apps stay available. Review new installs here.")
    @Composable fun option(text: String, checked: Boolean, update: (Boolean) -> Unit) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(checked, update)
            Text(text)
        }
    }
    for ((key, title) in games + alternate) {
        if (guard.installed(key) || key in choices) {
            option(title + if (key in alternate) " · always restricted" else " · daily limit", key in choices) {
                choices = if (it) choices + key else choices - key
            }
        }
    }
    option("Family DNS, VPN settings lock and Chrome filtering", family) { family = it }
    Text("Start with automatic Private DNS and no existing Chrome policies. DNS may interrupt connectivity. Chrome settings do not cover other apps. Games need exact alarm access.")
    option("I reviewed the selection, have recovery access and consent", consent) { consent = it }
    action("Apply selected policies", "apply", consent)
    option("I verified a selected game is suspended on this physical device. Remove all restrictions to test recovery.", drill) { drill = it }
    action("Run recovery drill", "drill", drill)
    if (guard.drill && !guard.strict) {
        Text("Strict mode blocks Settings reset, safe boot, date changes, app control and uninstall. Recovery requires this code. Hardware recovery remains possible.")
        option("I tested recovery and essential apps on this physical phone and explicitly consent to strict mode", strict) { strict = it }
        action("Enable strict mode", "strict", strict)
    }
}
