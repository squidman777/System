package com.me.system

import android.content.Intent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
fun SecurityPanel(section: String) {
    val c = LocalContext.current
    val g = remember { Guard(c) }
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf("") }
    var operation by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var managed by remember { mutableStateOf(g.managedMode) }
    var vpn by remember { mutableStateOf(g.local || !managed) }
    var dns by remember { mutableStateOf(g.family || !g.managedMode) }
    var host by remember { mutableStateOf(g.provider) }
    var permanent by remember { mutableStateOf(g.permanent) }
    var daily by remember { mutableStateOf(g.daily) }
    var step by remember { mutableIntStateOf(1) }
    var strictConsent by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        result = if (VpnService.prepare(c) == null) "Permission granted. Apply to start." else "VPN permission required."
    }
    val enrollment = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        result = if (g.adminActive) "Device Administrator active" else "Device Administrator inactive"
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        result = if (it) "Notifications allowed" else "Alerts unavailable"
    }
    @Composable fun ask(label: String, key: String, allowed: Boolean = true) {
        Action({ title = label; operation = key },enabled = allowed && !busy) { Text(label) }
    }
    @Composable fun toggle(label: String, checked: Boolean, change: (Boolean)->Unit) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(checked,change); Text(label)
        }
    }
    @Composable fun settings(label: String, intent: String) {
        Action({ runCatching { c.startActivity(Intent(intent).apply {
                if (intent == Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    data = android.net.Uri.fromParts("package",c.packageName,null)
            }) }.onFailure { result = "Find $label in Android Settings." } }) { Text(label) }
    }
    if (result.isNotBlank()) Text(result)
    if (section == "legacy") {
        if (!g.configured) {
            Text("Set the trusted-person code in Settings first.")
            return
        }
        Text("Android can show a warning before administrator removal. Native Settings can still remove it or stop the VPN without the System code.")
        if (android.os.Build.VERSION.SDK_INT >= 33)
            Action({ notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow interruption alerts") }
        if (g.adminActive) ask("Disable Device Administrator","removeAdmin")
        else Action({
            runCatching {
                enrollment.launch(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,ComponentName(c,Admin::class.java))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,"Adds a deactivation step before uninstall. Android Settings retains control."))
            }.onFailure { result = "Open Android Settings → Device admin apps → System." }
        }) { Text("Enable Device Administrator") }
        Text("For automatic startup, open VPN settings and select System → Always-on VPN. Keep Block connections without VPN off. This VPN filters DNS only.")
        Action({
            val intent = VpnService.prepare(c)
            if (intent == null) result = "Permission granted. Authorize reconnect." else permission.launch(intent)
        }) { Text("Restore VPN permission") }
        Action({ result = if (g.turnVpnOn()) "VPN turning on." else "Restore VPN permission first. Managed mode uses its own setup." }) { Text("Turn VPN on (no code)") }
        if (g.local) ask("Disconnect filtering VPN","disconnect")
        Action({ c.startActivity(Intent(c,GateActivity::class.java)) }) { Text("Settings page gate") }
        Action({ c.startActivity(Intent(c,DomainActivity::class.java)) }) { Text("Blocked domains") }
    } else if (section == "code") {
        if (!g.configured) ask("Create administrator code","setup") else {
            ask("Verify administrator code","check")
            ask("Change administrator code","rotate")
        }
    } else if (section == "recovery") {
        if (g.configured) ask("Authorized recovery · remove all restrictions","recover")
        else Text("No administrator configured")
    } else {
        Text("SETUP   /   $step of 6")
        when (step) {
            1 -> {
                if (!g.available) Text("Managed requires a privately signed APK on an eligible phone. Check the MAX guide before enrollment. Do not reset your phone.")
                Text("Standard needs no reset. Android can stop or uninstall System, disconnect VPN or revoke access. Managed requires a personally signed owner installation. Recover first to leave Managed.")
                Action({ managed = false; vpn = true },enabled = !g.managedMode) { Text("Standard") }
                Action({ managed = true; dns = true; vpn = g.local },enabled = g.available) { Text("Managed") }
                Text(if (managed) "Managed selected" else "Standard selected")
            }
            2 -> SecurityPanel("code")
            3 -> {
                Text("DNS only. CleanBrowsing receives domain queries over TLS. No HTTPS inspection. Encrypted browser DNS and direct addresses may bypass filtering. Use Automatic Private DNS in Standard. Only one VPN can run.")
                if (managed) Text("Managed DNS and VPN settings locks required. Check Chrome policy separately.")
                toggle(if (managed) "Authorize always-on DNS VPN without lockdown" else "DNS-only VPN · restart when permitted",vpn) { vpn = it }
                if (vpn && !managed) {
                    Action({
                        val intent = VpnService.prepare(c)
                        if (intent == null) result = "VPN permission granted" else permission.launch(intent)
                    }) { Text("Grant Android VPN permission") }
                }
                Text(host)
                Action({host = if (host == FAMILY) ADULT else FAMILY}) { Text("Switch Family (recommended) / Adult") }
                if (android.os.Build.VERSION.SDK_INT >= 33) Action({notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)}) { Text("Allow protection alerts") }
            }
            4 -> {
                Text("Select restricted and entertainment apps. Tap to cycle. Daily shares 30 minutes after daytime quests. Always stays blocked. Only reviewed nonessential apps are listed. Never select school, contact or recovery tools.")
                val apps = catalog.filterKeys { g.installed(it) || it in daily || it in permanent }
                if (apps.isEmpty()) Text("No eligible installed apps")
                apps.forEach { (pkg,label) ->
                    Action({
                        when(pkg) {
                            in permanent -> { permanent -= pkg; daily += pkg }
                            in daily -> daily -= pkg
                            else -> permanent += pkg
                        }
                    }) { Text(label + when(pkg) { in permanent -> " · Always blocked"; in daily -> " · Daily"; else -> " · Permitted" }) }
                }
            }
            5 -> {
                Text("For app limits enable System in Accessibility and Usage access. Foreground package events measure shared time and return blocked apps to Home. No messages or screen contents are read.")
                settings("Accessibility",Settings.ACTION_ACCESSIBILITY_SETTINGS)
                settings("Usage access",Settings.ACTION_USAGE_ACCESS_SETTINGS)
                if (managed && android.os.Build.VERSION.SDK_INT >= 31) settings("Alarms & reminders",Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                Text("Filter · ${if (vpn || managed && dns) host else "off"}\nAlways · ${permanent.map { catalog[it] }}\nDaily · ${daily.map { catalog[it] }}")
                if (managed) Text("Always-on VPN · " + if (vpn) "System, no lockdown" else "Off · managed Private DNS only")
                toggle("I authorize these nonessential selections and current school and exam commitments. I understand connectivity can be affected.",consent) { consent = it }
                ask("Apply " + if (managed) "Managed" else "Standard", if (managed) "apply" else "standard",consent)
            }
            6 -> {
                Text("Check VPN and resolver above. Test a selected app, verify calls and school apps, then test offline recovery. Reapply after recovery.")
                Action({ scope.launch { g.reconcile(); FilterVpn.ensure(c,true); result = g.report()["Policy integrity"].orEmpty() } }) { Text("Verify protection") }
                if (g.available && g.managedMode && !g.strict) {
                    Text("Turn off mobile data and Wi-Fi. This drill removes all restrictions. Verify access offline, then reapply the identical selection online.")
                    ask("I verified the restrictions · run offline recovery drill","drill")
                    if (g.drill && BuildConfig.BUILD_TYPE == "release") {
                        Text("Strict requests restrictions on System force-stop, clearing data, safe boot, Settings reset, date changes, app control and uninstall. Keep the recovery code offline.")
                        toggle("I verified offline recovery, connectivity and essential apps on this phone with this personal release key.",strictConsent) { strictConsent = it }
                        ask("I consent to strict mode","strict",strictConsent)
                    }
                }
            }
        }
        Row {
            if (step > 1) Action({ step--; consent = false }) { Text("Back") }
            if (step < 6) Action({ step++; consent = false },enabled = !busy) { Text("Next") }
        }
        if (g.gamesManaged) ask("Approve today’s reduced workload","approve")
    }
    if (operation.isEmpty()) return
    Dialog({ if (!busy) operation = "" },properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        var code by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        LaunchedEffect(operation) { delay(90000); if (!busy) operation = "" }
        Column(Modifier.background(Color.Black).verticalScroll(rememberScrollState())) {
            Window {
                Text("SYSTEM WARNING",color = MaterialTheme.colorScheme.primary)
                Text(title)
                @Composable fun secret(label: String, value: String, update: (String)->Unit) {
                    OutlinedTextField(value,{update(it.take(128))},label={Text(label)},singleLine=true,
                        visualTransformation=PasswordVisualTransformation(),enabled=!busy,
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,autoCorrectEnabled=false))
                }
                if (operation != "setup") secret("Administrator code",code) { code = it }
                val changing = operation in listOf("setup","rotate")
                if (changing) {
                    Text("Trusted person only · 10–128 characters. Keep a private backup. No master code.")
                    secret("New code",next) { next = it }
                    secret("Repeat",repeat) { repeat = it }
                }
                Action({
                    busy = true
                    val key = operation
                    val input = code.toCharArray()
                    val replacement = next.toCharArray()
                    code = ""; next = ""; repeat = ""
                    scope.launch {
                        try {
                            result = if (key == "setup") g.setup(replacement)
                            else g.request(input,key,permanent + daily,managed || dns,true,host,daily,vpn,vpn && managed,replacement)
                        } finally { input.fill(' '); replacement.fill(' '); busy = false; operation = ""; consent = false; strictConsent = false }
                    }
                },enabled = !busy && (operation == "setup" || code.isNotEmpty()) &&
                    (!changing || next.length >= 10 && next == repeat)) { Text("AUTHORIZE") }
                Action({operation = ""},enabled = !busy) { Text("CANCEL") }
            }
        }
    }
}
