package com.vaani.assistant.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream

enum class ShizukuStatus(val label: String) {
    READY("READY"),
    NEEDS_PERMISSION("Tap to Allow"),
    NOT_RUNNING("Start Shizuku"),
    NOT_INSTALLED("Optional")
}

/**
 * Clean optional Shizuku bridge for Bhumika AI using the official Apache-2.0 Shizuku SDK.
 * Provides rock-solid fallback execution (swipe, tap, notification shade, quick settings,
 * call answer/end) whenever the user runs Shizuku — zero impact when Shizuku is absent.
 */
object VaaniShizukuBridge {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQ_CODE = 4210
    private const val MIN_VERSION = 11

    fun status(context: Context): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            return if (isInstalled(context)) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }
        val old = runCatching { Shizuku.isPreV11() || Shizuku.getVersion() < MIN_VERSION }.getOrDefault(true)
        if (old) return ShizukuStatus.NOT_RUNNING
        val granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.NEEDS_PERMISSION
    }

    fun isReady(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun requestPermission(onResult: (Boolean) -> Unit) {
        runCatching {
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != REQ_CODE) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    onResult(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(REQ_CODE)
        }.onFailure {
            onResult(false)
        }
    }

    suspend fun runShell(command: String, timeoutMs: Long = 3500L): Boolean {
        if (!isReady()) return false
        return withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.IO) {
                val server = runCatching {
                    Shizuku.getBinder()?.let(IShizukuService.Stub::asInterface)
                }.getOrNull() ?: return@withContext false

                val proc = runCatching {
                    server.newProcess(arrayOf("sh", "-c", command), null, null)
                }.getOrNull() ?: return@withContext false

                try {
                    coroutineScope {
                        val outJob = async(Dispatchers.IO) {
                            runCatching {
                                proc.inputStream?.let { pfd ->
                                    ParcelFileDescriptor.AutoCloseInputStream(pfd).use { drain(it) }
                                }
                            }
                        }
                        val errJob = async(Dispatchers.IO) {
                            runCatching {
                                proc.errorStream?.let { pfd ->
                                    ParcelFileDescriptor.AutoCloseInputStream(pfd).use { drain(it) }
                                }
                            }
                        }
                        val exit = runCatching { proc.waitFor() }.getOrDefault(-1)
                        outJob.await()
                        errJob.await()
                        exit == 0
                    }
                } finally {
                    runCatching { proc.destroy() }
                }
            }
        } ?: false
    }

    private fun drain(input: java.io.InputStream) {
        val buf = ByteArray(1024)
        val out = ByteArrayOutputStream()
        while (out.size() < 8192) {
            val n = input.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
    }

    suspend fun tap(x: Int, y: Int): Boolean =
        runShell("input tap $x $y")

    suspend fun longPress(x: Int, y: Int, durationMs: Long): Boolean =
        runShell("input swipe $x $y $x $y ${durationMs.coerceIn(500L, 10000L)}")

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long = 240L): Boolean =
        runShell("input swipe $x1 $y1 $x2 $y2 ${durationMs.coerceIn(120L, 800L)}")

    suspend fun expandNotifications(): Boolean =
        runShell("cmd statusbar expand-notifications")

    suspend fun expandQuickSettings(): Boolean =
        runShell("cmd statusbar expand-settings")

    suspend fun answerCall(): Boolean =
        runShell("input keyevent KEYCODE_HEADSETHOOK")

    suspend fun endCall(): Boolean =
        runShell("input keyevent KEYCODE_ENDCALL")

    suspend fun pressEnter(): Boolean =
        runShell("input keyevent 66")

    suspend fun pressKey(keyCode: Int): Boolean =
        runShell("input keyevent $keyCode")

    suspend fun pressBack(): Boolean = pressKey(4)
    suspend fun pressHome(): Boolean = pressKey(3)
    suspend fun pressTab(): Boolean = pressKey(61)
    suspend fun pressBackspace(): Boolean = pressKey(67)
    suspend fun pressPaste(): Boolean = pressKey(279)

    /**
     * Escapes ASCII text cleanly for POSIX `sh -c` + Android `input text`.
     * Replaces spaces with `%s` (Android `input text` convention) and escapes shell metacharacters.
     */
    fun escapeForInputText(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when (ch) {
                ' ' -> sb.append("%s")
                '\n' -> sb.append("\\n")
                '\\', '\'', '"', '`', '$', '&', '|', ';', '(', ')', '<', '>', '*', '?', '[', ']', '#', '!', '~' -> {
                    sb.append('\\').append(ch)
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun isPureAscii(text: String): Boolean = text.all { it.code in 32..126 || it == '\n' }

    /**
     * Elevated Shizuku text typing fallback:
     * - For pure ASCII: uses `input text` directly with safe POSIX escaping.
     * - For Hindi (Devanagari) / emoji / Unicode: sets clipboard cleanly on main thread and dispatches `KEYCODE_PASTE` (279).
     */
    suspend fun inputText(context: Context, rawText: String): Boolean {
        if (!isReady() || rawText.isEmpty()) return false
        return if (isPureAscii(rawText) && !rawText.contains('\n')) {
            runShell("input text ${escapeForInputText(rawText)}")
        } else {
            val clipboardOk = withContext(Dispatchers.Main) {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("bhumika_input", rawText))
                    true
                }.getOrDefault(false)
            }
            if (!clipboardOk) return false
            kotlinx.coroutines.delay(90L)
            pressPaste()
        }
    }
}
