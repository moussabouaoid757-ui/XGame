package com.xgame

import android.content.Intent
import android.os.IBinder
import android.os.RemoteException
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

class XGameUserService : Shizuku.UserService() {

    private val binder = object : IXGameService.Stub() {
        override fun destroy() {
            stopSelf()
        }

        @Throws(RemoteException::class)
        override fun listGameModes(packageName: String): String {
            if (!isValidPackage(packageName)) return "اسم الحزمة غير صالح"
            return runCommand("cmd", "game", "list-modes", packageName)
        }

        @Throws(RemoteException::class)
        override fun setGameMode(packageName: String, mode: String): String {
            if (!isValidPackage(packageName)) return "اسم الحزمة غير صالح"
            if (mode !in setOf("standard", "performance", "battery")) return "وضع غير مسموح"
            return runCommand("cmd", "game", "mode", mode, packageName)
        }
    }

    override fun onBind(intent: Intent): IBinder = binder

    private fun isValidPackage(value: String): Boolean =
        value.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))

    private fun runCommand(vararg command: String): String {
        return try {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            val finished = process.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "انتهت مهلة تنفيذ الأمر"
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            "exit=${process.exitValue()}\\n${output.ifBlank { "تم تنفيذ الأمر دون رسالة." }}"
        } catch (error: Throwable) {
            "خطأ: ${error.javaClass.simpleName}: ${error.message ?: "غير معروف"}"
        }
    }
}
