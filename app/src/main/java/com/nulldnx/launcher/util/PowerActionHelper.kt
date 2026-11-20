package com.nulldnx.launcher.util

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import com.nulldnx.launcher.R
import com.nulldnx.launcher.receiver.AdminReceiver
import com.nulldnx.launcher.service.LauncherAccessibilityService

object PowerActionHelper {

    @Suppress("DEPRECATION")
    fun vibrate(context: Context, millis: Long = 40) {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
                    } catch (_: Exception) {
                        vibrator.vibrate(millis)
                    }
                } else {
                    vibrator.vibrate(millis)
                }
            }
        } catch (_: Exception) {}
    }

    fun lockScreen(activity: Activity) {
        vibrate(activity, 40)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (LauncherAccessibilityService.isRunning()) {
                val locked = LauncherAccessibilityService.lockScreen()
                if (locked) return
            }
        }

        // On Android 8.1 and below (e.g. Samsung Galaxy J2 Core / API 27),
        // or as fallback if Accessibility lock is unavailable, use DevicePolicyManager (Device Admin)
        lockWithDeviceAdmin(activity)
    }

    private fun lockWithDeviceAdmin(activity: Activity) {
        val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminComponent = ComponentName(activity, AdminReceiver::class.java)

        if (dpm != null && dpm.isAdminActive(adminComponent)) {
            try {
                dpm.lockNow()
                return
            } catch (_: Exception) {}
        }

        // Try root shell fallback if available on device
        if (tryRootLock()) {
            return
        }

        Toast.makeText(activity, R.string.device_admin_prompt, Toast.LENGTH_LONG).show()
        try {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    activity.getString(R.string.device_admin_desc)
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun tryRootLock(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "input keyevent 26"))
            process.waitFor() == 0
        } catch (_: Exception) {
            false
        }
    }

    fun openPowerMenu(activity: Activity) {
        if (LauncherAccessibilityService.isRunning()) {
            LauncherAccessibilityService.openPowerDialog()
        } else {
            Toast.makeText(activity, R.string.accessibility_prompt, Toast.LENGTH_SHORT).show()
            LauncherAccessibilityService.openAccessibilitySettings(activity)
        }
    }
}
