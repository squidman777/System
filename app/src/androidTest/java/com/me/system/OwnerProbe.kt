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
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            runBlocking { exercise(result) }
            result.putString("ownerResult", "PASS")
            finish(Activity.RESULT_OK, result)
        } catch (error: Throwable) {
            result.putString("failure", error.javaClass.simpleName + " at " +
                error.stackTrace.firstOrNull { it.className.contains("OwnerProbe") }?.lineNumber)
            finish(Activity.RESULT_CANCELED, result)
        }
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
            dpm.setUninstallBlocked(admin, c.packageName, true)
            check(dpm.isUninstallBlocked(admin, c.packageName))
            check(guard.request(code.toCharArray(), "recover").startsWith("Restrictions removed"))
            check(!dpm.isUninstallBlocked(admin, c.packageName))
            val applied = guard.request(code.toCharArray(), "apply", dns = true, consent = true)
            if (guard.family) {
                check(!applied.contains("incomplete"))
                check(dpm.getGlobalPrivateDnsHost(admin) == FAMILY)
                dpm.clearUserRestriction(admin, locks.first())
                check(guard.report()["Policy integrity"].orEmpty().contains("unlocked"))
                guard.reconcile(android.content.Intent.ACTION_BOOT_COMPLETED)
                check(locks.all { dpm.getUserRestrictions(admin).getBoolean(it) })
                result.putString("dnsResult", "Family host and locks verified; content not tested")
            } else {
                check(applied.contains("incomplete"))
                check(locks.none { dpm.getUserRestrictions(admin).getBoolean(it) })
                check(dpm.setGlobalPrivateDnsModeSpecifiedHost(admin, FAMILY) ==
                    DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING)
                result.putString("dnsResult", "Resolver unreachable on CI; rollback verified")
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
