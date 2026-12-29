package com.xgame.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/**
 * Executes commands through Shizuku only.
 *
 * This class deliberately has no silent ROOT fallback. A future root backend
 * must be implemented and permission-checked independently.
 */
object ShellManager {

    suspend fun execute(
        command: String,
        timeoutMs: Long = 15_000L
    ): ShellResult {
        if (command.isBlank()) return ShellResult.failure("Command is empty.")
        if (timeoutMs <= 0L) return ShellResult.failure("Timeout must be positive.")
        if (!ShizukuManager.isBinderAlive()) {
            return ShellResult.failure("Shizuku is not running.")
        }
        if (!ShizukuManager.hasPermission()) {
            return ShellResult.failure("XGame has not been granted Shizuku permission.")
        }

        var process: Process? = null
        return try {
            val runningProcess = Shizuku.newProcess(
                arrayOf("sh", "-c", command),
                null,
                null
            )
            process = runningProcess

            coroutineScope {
                val stdoutTask = async(Dispatchers.IO) {
                    runningProcess.inputStream.bufferedReader().use { it.readText() }
                }
                val stderrTask = async(Dispatchers.IO) {
                    runningProcess.errorStream.bufferedReader().use { it.readText() }
                }

                val completed = withContext(Dispatchers.IO) {
                    runningProcess.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
                }

                if (!completed) {
                    runningProcess.destroyForcibly()
                }

                // Destroying a timed-out process closes its streams, allowing
                // both readers to finish instead of leaving blocked coroutines.
                val stdout = stdoutTask.await()
                val stderr = stderrTask.await()

                if (!completed) {
                    ShellResult.timeout(timeoutMs, stdout, stderr)
                } else {
                    ShellResult(
                        exitCode = runningProcess.exitValue(),
                        stdout = stdout,
                        stderr = stderr
                    )
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            ShellResult.failure("Shizuku permission denied: ${error.message.orEmpty()}")
        } catch (error: Throwable) {
            ShellResult.failure(
                "Shell execution failed: ${error.message ?: error.javaClass.simpleName}"
            )
        } finally {
            if (process?.isAlive == true) {
                process.destroyForcibly()
            }
        }
    }
}
