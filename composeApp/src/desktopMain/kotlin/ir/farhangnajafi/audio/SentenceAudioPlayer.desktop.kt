package ir.farhangnajafi.audio

import java.io.File
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

actual class SentenceAudioPlayer {
    private val activeProcess = AtomicReference<Process?>(null)
    private var activeCallback: ((Boolean, String?) -> Unit)? = null

    private fun notifyState(callback: ((Boolean, String?) -> Unit)?, isPlaying: Boolean, error: String?) {
        if (callback == null) return
        SwingUtilities.invokeLater { callback(isPlaying, error) }
    }

    actual fun playSentence(
        entryId: String,
        arabicText: String,
        onStateChanged: (isPlaying: Boolean, errorMessage: String?) -> Unit
    ) {
        stop()
        activeCallback = onStateChanged

        val resourcePath = "/audio/sentences/$entryId.ogg"
        val stream = object {}.javaClass.getResourceAsStream(resourcePath)
        if (stream == null) {
            notifyState(onStateChanged, false, "فایل صوتی OGG/Opus این جمله هنوز داخل منابع نسخه دسکتاپ قرار نگرفته است.")
            return
        }

        Thread {
            var tmpFile: File? = null
            try {
                tmpFile = File.createTempFile("najafi-$entryId-", ".ogg")
                stream.use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output) }
                }
                val process = ProcessBuilder("ffplay", "-nodisp", "-autoexit", "-loglevel", "quiet", tmpFile.absolutePath)
                    .start()
                activeProcess.set(process)
                notifyState(onStateChanged, true, null)
                process.waitFor()
                notifyState(onStateChanged, false, null)
            } catch (_: Exception) {
                notifyState(onStateChanged, false, "برای پخش فایل OGG/Opus در دسکتاپ، ابزار ffplay باید در سیستم نصب باشد.")
            } finally {
                activeProcess.set(null)
                tmpFile?.delete()
            }
        }.start()
    }

    actual fun stop() {
        activeProcess.getAndSet(null)?.destroyForcibly()
        notifyState(activeCallback, false, null)
        activeCallback = null
    }

    actual fun release() {
        stop()
    }
}
