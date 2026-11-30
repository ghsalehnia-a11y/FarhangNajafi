package ir.farhangnajafi

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ir.farhangnajafi.audio.SentenceAudioPlayer
import ir.farhangnajafi.data.DictionaryRepository
import ir.farhangnajafi.db.DatabaseDriverFactory
import ir.farhangnajafi.db.NajafiDatabase
import ir.farhangnajafi.ui.FarhangApp

fun main() = application {
    val driver = DatabaseDriverFactory().createDriver()
    val database = NajafiDatabase(driver)
    val repository = DictionaryRepository(database)
    val audioPlayer = SentenceAudioPlayer()

    val seedJson = object {}.javaClass.getResourceAsStream("/najafi_dictionary.json")
        ?.bufferedReader()
        ?.use { it.readText() }
        ?: "[]"

    val commonSentencesJson = runCatching {
        object {}.javaClass.getResourceAsStream("/common_sentences.json")
            ?.bufferedReader()
            ?.use { it.readText() }
    }.getOrNull() ?: "[]"

    Window(
        onCloseRequest = {
            audioPlayer.release()
            exitApplication()
        },
        title = "فرهنگ نجفی | Farhang Najafi",
        state = rememberWindowState(width = 1100.dp, height = 760.dp)
    ) {
        FarhangApp(
            repository = repository,
            initialJsonSeed = seedJson,
            audioPlayer = audioPlayer,
            commonSentencesSeedJson = commonSentencesJson
        )
    }
}
