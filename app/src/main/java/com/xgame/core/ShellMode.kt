package com.xgame.core

/**
 * Available command execution backends.
 *
 * ROOT is reserved for a future, separately verified root backend.
 * The current implementation only executes through Shizuku.
 */
enum class ShellMode {
    SHIZUKU,
    ROOT,
    NONE
}
