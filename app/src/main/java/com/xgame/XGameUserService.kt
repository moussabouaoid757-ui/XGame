package com.xgame

import android.os.RemoteException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class XGameUserService : IXGameService.Stub() {

    override fun destroy() {
        runCatching { runCommand("dumpsys", "SurfaceFlinger", "--timestats", "-disable") }
        System.exit(0)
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

    @Throws(RemoteException::class)
    override fun readThermalInfo(): String {
        return runCommand("dumpsys", "thermalservice")
    }

    @Throws(RemoteException::class)
    override fun startFrameCapture(): String {
        return runCommand("dumpsys", "SurfaceFlinger", "--timestats", "-clear", "-enable")
    }

    @Throws(RemoteException::class)
    override fun readFrameStats(packageName: String): String {
        if (!isValidPackage(packageName)) return "اسم الحزمة غير صالح"
        val dump = runCommand("dumpsys", "SurfaceFlinger", "--timestats", "-dump")
        if (dump.startsWith("خطأ:") || dump.startsWith("exit=1")) return dump

        val lines = dump.lines()
        val matchingBlocks = mutableListOf<String>()
        for (index in lines.indices) {
            if (lines[index].trim() == "packageName = $packageName") {
                var start = index
                while (start > 0 && lines[start - 1].isNotBlank()) start--
                var end = index + 1
                while (end < lines.size && lines[end].isNotBlank()) end++
                matchingBlocks.add(lines.subList(start, end).joinToString("\n"))
            }
        }

        if (matchingBlocks.isEmpty()) {
            return "غير متاح: لم يعرض SurfaceFlinger طبقة إطارات لهذه اللعبة خلال جلسة التسجيل. جرّب اللعب مدة أطول أو قد لا يدعم الجهاز هذه الإحصاءات."
        }

        val block = matchingBlocks.maxByOrNull { block ->
            Regex("""totalFrames\s*=\s*(\d+)""").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        } ?: return "غير متاح: لا توجد طبقة قابلة للتحليل."

        val fps = Regex("""averageFPS\s*=\s*([0-9]+(?:\.[0-9]+)?)""").find(block)?.groupValues?.get(1)
            ?: return "غير متاح: لم يقدم SurfaceFlinger متوسط FPS لهذه الطبقة."
        val frames = Regex("""totalFrames\s*=\s*(\d+)""").find(block)?.groupValues?.get(1) ?: "—"
        val dropped = Regex("""droppedFrames\s*=\s*(\d+)""").find(block)?.groupValues?.get(1) ?: "—"
        val refresh = Regex("""displayRefreshRate\s*=\s*(\d+)""").find(block)?.groupValues?.get(1) ?: "—"
        return "FPS=$fps\nFRAMES=$frames\nDROPPED=$dropped\nREFRESH=$refresh"
    }

    @Throws(RemoteException::class)
    override fun stopFrameCapture(): String {
        return runCommand("dumpsys", "SurfaceFlinger", "--timestats", "-disable")
    }

    private fun isValidPackage(value: String): Boolean =
        value.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))

    private fun runCommand(vararg command: String): String {
        return try {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            val outputFuture = CompletableFuture.supplyAsync {
                process.inputStream.bufferedReader().use { it.readText() }
            }
            val finished = process.waitFor(12, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "خطأ: انتهت مهلة تنفيذ الأمر"
            }
            val output = runCatching { outputFuture.get(2, TimeUnit.SECONDS) }
                .getOrDefault("تعذر قراءة خرج الأمر")
                .trim()
                .take(80_000)
            "exit=\${process.exitValue()}\n\${output.ifBlank { "تم تنفيذ الأمر دون رسالة." }}"
        } catch (error: Throwable) {
            "خطأ: \${error.javaClass.simpleName}: \${error.message ?: "غير معروف"}"
        }
    }
}
