package com.me.system

import android.app.Activity
import android.app.Instrumentation
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.os.Bundle
import android.os.UserManager
import kotlinx.coroutines.runBlocking
import java.util.UUID

/** Runs only on the disposable CI AVD with the isolated development application ID. */
class OwnerProbe : Instrumentation() {
    private var unmanaged = false
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        unmanaged = arguments?.getString("standard") == "true"
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            runBlocking { if (unmanaged) standard(result) else exercise(result) }
            result.putString("ownerResult", "PASS")
            finish(Activity.RESULT_OK, result)
        } catch (error: Throwable) {
            result.putString("failure", error.javaClass.simpleName + " at " +
                error.stackTrace.firstOrNull { it.className.contains("OwnerProbe") }?.lineNumber)
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun awaitState(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(100)
        }
        check(condition())
    }

    private suspend fun standard(result: Bundle) {
        val c = targetContext
        check(c.packageName == "com.me.system.probe")
        val guard = Guard(c)
        check(!guard.owner && !guard.configured)
        val code = UUID.randomUUID().toString()
        guard.setup(code.toCharArray())
        check(android.net.VpnService.prepare(c) == null)
        guard.request(code.toCharArray(),"standard",consent=true,vpn=true)
        check(guard.local)
        try {
            repeat(60) {
                if (FilterVpn.status(c).startsWith("Degraded · reconnect") ||
                    FilterVpn.status(c).startsWith("Unverified")) Thread.sleep(250)
            }
            val answers = listOf(DnsWire.V4,DnsWire.V6).map { ip ->
                java.net.DatagramSocket().use { socket ->
                    socket.soTimeout = 50000
                    val q = DnsWire.probe
                    socket.send(java.net.DatagramPacket(q,q.size,java.net.InetAddress.getByName(ip),53))
                    val a = java.net.DatagramPacket(ByteArray(4096),4096)
                    socket.receive(a)
                    check(DnsWire.valid(q,a.data.copyOf(a.length)))
                    val rc = a.data[3].toInt() and 15
                    check(rc == 2 || (rc == 0 && DnsWire.word(a.data,6) > 0))
                    if (rc == 2) "SERVFAIL (no upstream proof)" else "example.org answered"
                }
            }
            result.putString("vpnResult", "UDP v4/v6 $answers " + FilterVpn.status(c))
            check(answers.all { it == "example.org answered" })
            val component = ComponentName(c, Admin::class.java)
            val device = c.getSystemService(DevicePolicyManager::class.java)
            val notifications = c.getSystemService(android.app.NotificationManager::class.java)
            fun enableAdmin() {
                shell("dpm set-active-admin --user 0 com.me.system.probe/com.me.system.Admin")
                awaitState { guard.adminActive && c.getSharedPreferences("guard",0).getBoolean("adminExpected",false) }
            }
            enableAdmin()
            check(!guard.owner)
            check(Admin().onDisableRequested(c,android.content.Intent()).isNotBlank())
            check(guard.request(UUID.randomUUID().toString().toCharArray(),"removeAdmin").contains("failed"))
            check(guard.adminActive)
            Thread.sleep(1300)
            check(guard.request(code.toCharArray(),"removeAdmin").startsWith("Device Administrator removed"))
            check(!guard.adminActive && !guard.adminInterrupted && FilterVpn.running())
            enableAdmin()
            // Android removal outside System's authorized path, equivalent to final Settings removal.
            device.removeActiveAdmin(component)
            awaitState { guard.adminInterrupted && notifications.activeNotifications.any { it.id == 51 } }
            check(FilterVpn.running())
            enableAdmin()
            check(guard.request(UUID.randomUUID().toString().toCharArray(),"disconnect").contains("failed"))
            check(guard.local && FilterVpn.running())
            Thread.sleep(1300)
            check(guard.request(code.toCharArray(),"disconnect").startsWith("Filtering VPN stopped"))
            check(!guard.local && !FilterVpn.running() && guard.adminActive)
            check(guard.request(code.toCharArray(),"reconnect").startsWith("Reconnect requested"))
            awaitState { FilterVpn.running() && FilterVpn.status(c).startsWith("VPN connected") }
            shell("appops set com.me.system.probe ACTIVATE_VPN ignore")
            check(android.net.VpnService.prepare(c) != null)
            awaitState { guard.vpnInterrupted && !FilterVpn.running() && notifications.activeNotifications.any { it.id == 52 } }
            check(guard.request(code.toCharArray(),"reconnect").startsWith("Grant Android"))
            shell("appops set com.me.system.probe ACTIVATE_VPN allow")
            check(android.net.VpnService.prepare(c) == null)
            check(guard.request(code.toCharArray(),"reconnect").startsWith("Reconnect requested"))
            awaitState { FilterVpn.running() && !guard.vpnInterrupted }
            check(guard.request("incorrect-input".toCharArray(),"recover").contains("failed"))
            check(guard.local)
            Thread.sleep(1300)
        } finally {
            check(guard.request(code.toCharArray(),"recover").startsWith("Restrictions removed"))
            awaitState { !guard.local && !FilterVpn.running() && !guard.adminActive }
            result.putString("tamperResult","Legacy removal, alerts, VPN revoke, reconnect, incorrect code and recovery passed")
        }
    }

    private fun shell(command: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    private suspend fun exercise(result: Bundle) {
        val c = targetContext
        check(c.packageName == "com.me.system.probe")
        val admin = ComponentName(c, Admin::class.java)
        val dpm = c.getSystemService(DevicePolicyManager::class.java)
        val guard = Guard(c)
        check(guard.available && !guard.configured)
        val code = UUID.randomUUID().toString()
        guard.setup(code.toCharArray())
        check(guard.configured)
        check(guard.request(UUID.randomUUID().toString().toCharArray(), "recover").contains("failed"))
        check(guard.request(code.toCharArray(), "check").contains("cooling"))
        Thread.sleep(1200)
        check(guard.request(code.toCharArray(), "check") == "Code verified")
        check(!guard.drill && !guard.strict)
        val trial = "com.me.system.trial"
        val locks = listOf(UserManager.DISALLOW_CONFIG_PRIVATE_DNS, UserManager.DISALLOW_CONFIG_VPN)
        try {
            // Recovery must remove restrictions and a real suspension recorded in the policy journal.
            check(dpm.setPackagesSuspended(admin, arrayOf(trial), true).isEmpty())
            check(dpm.isPackageSuspended(admin, trial))
            c.getSharedPreferences("guard", 0).edit().putStringSet("affected", setOf(trial))
                .putBoolean("dnsTouched", true).apply()
            locks.forEach { dpm.addUserRestriction(admin, it) }
            check(locks.all { dpm.getUserRestrictions(admin).getBoolean(it) })
            check(guard.request(code.toCharArray(), "recover").startsWith("Restrictions removed"))
            check(!dpm.isPackageSuspended(admin, trial))
            check(locks.none { dpm.getUserRestrictions(admin).getBoolean(it) })
            // Isolated, immediately reverted API checks. Never activate strict mode.
            for (flag in listOf(UserManager.DISALLOW_APPS_CONTROL, UserManager.DISALLOW_SAFE_BOOT,
                    UserManager.DISALLOW_FACTORY_RESET, UserManager.DISALLOW_CONFIG_DATE_TIME)) {
                try {
                    dpm.addUserRestriction(admin, flag)
                    check(dpm.getUserRestrictions(admin).getBoolean(flag))
                } finally { dpm.clearUserRestriction(admin, flag) }
                check(!dpm.getUserRestrictions(admin).getBoolean(flag))
            }
            dpm.setUserControlDisabledPackages(admin,listOf(c.packageName))
            check(c.packageName in dpm.getUserControlDisabledPackages(admin))
            dpm.setUninstallBlocked(admin, c.packageName, true)
            check(dpm.isUninstallBlocked(admin, c.packageName))
            check(guard.request(code.toCharArray(), "recover").startsWith("Restrictions removed"))
            check(!dpm.isUninstallBlocked(admin, c.packageName))
            check(c.packageName !in dpm.getUserControlDisabledPackages(admin))
            check(guard.request(code.toCharArray(),"strict",consent=true).contains("incomplete"))
            check(!guard.strict)
            val applied = guard.request(code.toCharArray(), "apply", dns = true, consent = true)
            if (guard.family) {
                check(!applied.contains("incomplete"))
                check(dpm.getGlobalPrivateDnsHost(admin) == FAMILY)
                dpm.clearUserRestriction(admin, locks.first())
                check(guard.report()["Policy integrity"].orEmpty().contains("unlocked"))
                guard.reconcile(android.content.Intent.ACTION_BOOT_COMPLETED)
                check(locks.all { dpm.getUserRestrictions(admin).getBoolean(it) })
                check(locks.all { c.getSystemService(UserManager::class.java).hasUserRestriction(it) })
                check(guard.request(code.toCharArray(),"drill",consent=true).contains("Disconnect"))
                check(guard.family && !guard.drill)
                check(!guard.request(code.toCharArray(),"apply",dns=true,consent=true,vpn=true,always=true).contains("incomplete"))
                check(dpm.getAlwaysOnVpnPackage(admin) == c.packageName)
                check(!dpm.isAlwaysOnVpnLockdownEnabled(admin))
                check(android.net.VpnService.prepare(c) == null)
                repeat(50) { if (!FilterVpn.running()) Thread.sleep(100) }
                check(FilterVpn.running())
                check(guard.request(UUID.randomUUID().toString().toCharArray(),"recover").contains("failed"))
                check(guard.family && locks.all { dpm.getUserRestrictions(admin).getBoolean(it) })
                try {
                    shell("cmd connectivity airplane-mode enable")
                    shell("svc wifi disable")
                    Thread.sleep(4500)
                    check(guard.request(code.toCharArray(),"drill",consent=true).startsWith("Recovery readback passed"))
                    check(!guard.family && !guard.local && !guard.pinned && !guard.strict)
                    check(dpm.getAlwaysOnVpnPackage(admin) == null)
                    check(locks.none { dpm.getUserRestrictions(admin).getBoolean(it) })
                    check(dpm.getGlobalPrivateDnsMode(admin) == DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC)
                } finally {
                    shell("cmd connectivity airplane-mode disable")
                    shell("svc wifi enable")
                }
                result.putString("dnsResult", "Family DNS, effective locks, always-on without lockdown, offline recovery passed. Content untested.")
            } else {
                check(applied.contains("incomplete"))
                check(locks.none { dpm.getUserRestrictions(admin).getBoolean(it) })
                check(dpm.setGlobalPrivateDnsModeSpecifiedHost(admin, FAMILY) ==
                    DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING)
                error("Resolver unreachable. Rollback verified but managed acceptance incomplete.")
            }
        } finally {
            guard.request(code.toCharArray(), "recover")
            dpm.setPackagesSuspended(admin, arrayOf(trial), false)
            dpm.setUninstallBlocked(admin, c.packageName, false)
            locks.forEach { dpm.clearUserRestriction(admin, it) }
            dpm.setGlobalPrivateDnsModeOpportunistic(admin)
        }
        check(!guard.strict && !guard.family && !guard.drill)
    }
}
