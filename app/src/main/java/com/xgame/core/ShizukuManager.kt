package com.xgame.core

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Small Shizuku state/permission facade.
 *
 * Call [requestPermission] from a user action. Re-check [hasPermission]
 * when the activity resumes because the permission dialog is external.
 */
object ShizukuManager {
    private const val REQUEST_CODE = 7401

    fun isBinderAlive(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean {
        if (!isBinderAlive()) return false
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun currentMode(): ShellMode =
        if (hasPermission()) ShellMode.SHIZUKU else ShellMode.NONE

    /**
     * Requests Shizuku access. Returns false if Shizuku is not running.
     * Permission is not assumed to be granted until [hasPermission] says so.
     */
    fun requestPermission(): Boolean {
        if (!isBinderAlive()) return false
        if (hasPermission()) return true
        return try {
            Shizuku.requestPermission(REQUEST_CODE)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
