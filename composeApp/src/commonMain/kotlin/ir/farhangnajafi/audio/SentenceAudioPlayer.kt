package ir.farhangnajafi.audio

expect class SentenceAudioPlayer {
    fun playSentence(
        entryId: String,
        arabicText: String,
        onStateChanged: (isPlaying: Boolean, errorMessage: String?) -> Unit
    )
    fun stop()
    fun release()
}
