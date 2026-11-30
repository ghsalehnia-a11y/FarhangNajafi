package ir.farhangnajafi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ir.farhangnajafi.audio.SentenceAudioPlayer
import ir.farhangnajafi.data.DictionaryRepository
import ir.farhangnajafi.db.DatabaseDriverFactory
import ir.farhangnajafi.db.NajafiDatabase
import ir.farhangnajafi.ui.FarhangApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val driver = DatabaseDriverFactory(this).createDriver()
        val database = NajafiDatabase(driver)
        val repository = DictionaryRepository(database)
        val audioPlayer = SentenceAudioPlayer(this)

        val seedJson = assets.open("najafi_dictionary.json").bufferedReader().use { it.readText() }
        val commonSentencesJson = runCatching {
            assets.open("common_sentences.json").bufferedReader().use { it.readText() }
        }.getOrDefault("[]")

        setContent {
            FarhangApp(
                repository = repository,
                initialJsonSeed = seedJson,
                audioPlayer = audioPlayer,
                commonSentencesSeedJson = commonSentencesJson
            )
        }
    }
}
