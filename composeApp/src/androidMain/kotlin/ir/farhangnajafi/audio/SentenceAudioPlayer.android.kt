package ir.farhangnajafi.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

actual class SentenceAudioPlayer(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var activeCallback: ((Boolean, String?) -> Unit)? = null

    private fun notifyState(callback: ((Boolean, String?) -> Unit)?, isPlaying: Boolean, error: String?) {
        if (callback == null) return
        mainHandler.post { callback(isPlaying, error) }
    }

    actual fun playSentence(
        entryId: String,
        arabicText: String,
        onStateChanged: (isPlaying: Boolean, errorMessage: String?) -> Unit
    ) {
        stop()
        activeCallback = onStateChanged

        val localCachedFile = File(context.filesDir, "audio/sentences/$entryId.ogg")
        val playedLocalFile = if (localCachedFile.exists() && localCachedFile.length() > 0L) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(localCachedFile.absolutePath)
                    setOnCompletionListener {
                        notifyState(activeCallback, false, null)
                        releasePlayerOnly()
                    }
                    setOnErrorListener { _, _, _ ->
                        notifyState(activeCallback, false, "خطا در پخش فایل صوتی ذخیره‌شده.")
                        releasePlayerOnly()
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                notifyState(onStateChanged, true, null)
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        if (playedLocalFile) return

        val assetPath = "audio/sentences/$entryId.ogg"
        val playedAsset = try {
            context.assets.openFd(assetPath).use { afd ->
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    setOnCompletionListener {
                        notifyState(activeCallback, false, null)
                        releasePlayerOnly()
                    }
                    setOnErrorListener { _, _, _ ->
                        notifyState(activeCallback, false, "خطا در پخش فایل صوتی OGG/Opus.")
                        releasePlayerOnly()
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                notifyState(onStateChanged, true, null)
            }
            true
        } catch (_: Exception) {
            false
        }

        if (playedAsset) return

        // Fallback to device Arabic TTS only if offline .ogg asset wasn't bundled yet
        ensureTts { ready ->
            if (!ready) {
                notifyState(
                    onStateChanged,
                    false,
                    "فایل صوتی OGG/Opus این جمله هنوز در بسته اندروید قرار نگرفته و موتور صوتی عربی دستگاه هم فعال نیست."
                )
                return@ensureTts
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    notifyState(onStateChanged, true, null)
                }

                override fun onDone(utteranceId: String?) {
                    notifyState(onStateChanged, false, null)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    notifyState(onStateChanged, false, "خطا در تلفظ صوتی جمله.")
                }
            })
            val result = tts?.speak(arabicText, TextToSpeech.QUEUE_FLUSH, null, entryId)
            if (result != TextToSpeech.SUCCESS) {
                notifyState(onStateChanged, false, "امکان پخش تلفظ در این دستگاه فراهم نشد.")
            } else {
                notifyState(onStateChanged, true, null)
            }
        }
    }

    private fun ensureTts(onReady: (Boolean) -> Unit) {
        if (ttsReady && tts != null) {
            onReady(true)
            return
        }
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val iraqLocale = Locale("ar", "IQ")
                val res = tts?.setLanguage(iraqLocale)
                val finalRes = if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale("ar")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                } else {
                    res
                }
                ttsReady = finalRes != TextToSpeech.LANG_MISSING_DATA && finalRes != TextToSpeech.LANG_NOT_SUPPORTED
                onReady(ttsReady)
            } else {
                ttsReady = false
                onReady(false)
            }
        }
    }

    private fun releasePlayerOnly() {
        mediaPlayer?.runCatching {
            if (isPlaying) stop()
            reset()
            release()
        }
        mediaPlayer = null
    }

    actual fun stop() {
        releasePlayerOnly()
        tts?.runCatching { stop() }
        notifyState(activeCallback, false, null)
        activeCallback = null
    }

    actual fun release() {
        stop()
        tts?.runCatching { shutdown() }
        tts = null
        ttsReady = false
    }
}
