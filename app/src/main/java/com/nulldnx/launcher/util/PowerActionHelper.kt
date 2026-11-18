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
                    vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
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
                if (!locked) {
                    lockWithDeviceAdmin(activity)
                }
            } else {
                Toast.makeText(activity, R.string.accessibility_prompt, Toast.LENGTH_SHORT).show()
                LauncherAccessibilityService.openAccessibilitySettings(activity)
            }
        } else {
            lockWithDeviceAdmin(activity)
        }
    }

    private fun lockWithDeviceAdmin(activity: Activity) {
        val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminComponent = ComponentName(activity, AdminReceiver::class.java)

        if (dpm != null && dpm.isAdminActive(adminComponent)) {
            dpm.lockNow()
        } else {
            Toast.makeText(activity, R.string.device_admin_prompt, Toast.LENGTH_SHORT).show()
            try {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        activity.getString(R.string.device_admin_desc)
                    )
                }
                activity.startActivity(intent)
            } catch (_: Exception) {}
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
