package com.orailnoor.privateagent

import android.content.Context
import java.io.File

/**
 * يشغّل llama-server (من مشروع llama.cpp الرسمي) كعملية محلية على 127.0.0.1.
 * الملف التنفيذي يُبنى في GitHub Actions ويُضمَّن باسم libllama_server.so.
 */
object LlamaServer {
    @Volatile
    private var process: Process? = null
    private val logBuffer = StringBuilder()

    private fun appendLog(line: String) {
        synchronized(logBuffer) {
            logBuffer.append(line).append('\n')
            if (logBuffer.length > 6000) {
                logBuffer.delete(0, logBuffer.length - 6000)
            }
        }
    }

    fun lastLog(): String = synchronized(logBuffer) { logBuffer.toString() }

    fun isRunning(): Boolean {
        val p = process ?: return false
        return try {
            p.exitValue()
            false
        } catch (e: IllegalThreadStateException) {
            true
        }
    }

    fun binaryFile(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libllama_server.so")

    /** يعيد null عند النجاح، أو رسالة الخطأ. */
    fun start(
        context: Context,
        modelPath: String,
        mmprojPath: String?,
        contextSize: Int,
        threads: Int,
        port: Int
    ): String? {
        stop()
        val binary = binaryFile(context)
        if (!binary.exists()) {
            return "محرك llama.cpp غير مضمّن في هذا الإصدار."
        }
        if (!File(modelPath).exists()) {
            return "ملف النموذج غير موجود."
        }
        val command = mutableListOf(
            binary.absolutePath,
            "-m", modelPath,
            "-c", contextSize.toString(),
            "-t", threads.toString(),
            "-np", "1",
            "--host", "127.0.0.1",
            "--port", port.toString()
        )
        if (mmprojPath != null) {
            if (!File(mmprojPath).exists()) {
                return "ملف mmproj غير موجود."
            }
            command.add("--mmproj")
            command.add(mmprojPath)
        }
        return try {
            synchronized(logBuffer) { logBuffer.setLength(0) }
            val builder = ProcessBuilder(command)
            builder.directory(context.filesDir)
            builder.redirectErrorStream(true)
            val p = builder.start()
            process = p
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { appendLog(it) }
                } catch (e: Exception) {
                    // انتهت العملية
                }
            }.start()
            null
        } catch (e: Exception) {
            "تعذّر تشغيل المحرك: ${e.message}"
        }
    }

    fun stop() {
        val p = process
        process = null
        if (p != null) {
            try {
                p.destroy()
                Thread.sleep(300)
                if (isRunningProcess(p)) {
                    p.destroyForcibly()
                }
            } catch (e: Exception) {
                // تجاهل
            }
        }
    }

    private fun isRunningProcess(p: Process): Boolean {
        return try {
            p.exitValue()
            false
        } catch (e: IllegalThreadStateException) {
            true
        }
    }
}
