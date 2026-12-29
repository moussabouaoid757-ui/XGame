package com.xgame.core

/**
 * Result of one shell command.
 *
 * A zero exit code is necessary, but callers should still read back
 * important Android settings to verify that the ROM applied them.
 */
data class ShellResult(
    val exitCode: Int?,
    val stdout: String = "",
    val stderr: String = "",
    val timedOut: Boolean = false
) {
    val isSuccess: Boolean
        get() = exitCode == 0 && !timedOut

    val output: String
        get() = stdout.ifBlank { stderr }

    companion object {
        fun failure(message: String) = ShellResult(
            exitCode = null,
            stderr = message
        )

        fun timeout(timeoutMs: Long, stdout: String = "", stderr: String = "") =
            ShellResult(
                exitCode = null,
                stdout = stdout,
                stderr = stderr.ifBlank { "Command timed out after ${timeoutMs} ms." },
                timedOut = true
            )
    }
}
