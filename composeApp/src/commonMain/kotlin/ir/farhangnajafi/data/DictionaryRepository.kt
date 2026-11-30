package ir.farhangnajafi.data

import ir.farhangnajafi.db.NajafiDatabase
import ir.farhangnajafi.model.CardProgress
import ir.farhangnajafi.model.CardState
import ir.farhangnajafi.model.CommonSentenceEntry
import ir.farhangnajafi.model.DailyReviewTrendPoint
import ir.farhangnajafi.model.NajafiEntry
import ir.farhangnajafi.model.ReviewQueueSnapshot
import ir.farhangnajafi.model.ReviewRating
import ir.farhangnajafi.model.ReviewStatsSummary
import ir.farhangnajafi.model.ReviewUndoSnapshot
import ir.farhangnajafi.model.SchedulerSettings
import ir.farhangnajafi.model.SearchFieldScope
import ir.farhangnajafi.srs.AnkiScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class DictionaryRepository(private val database: NajafiDatabase) {
    private val queries = database.najafiDictionaryQueries
    private val json = Json { ignoreUnknownKeys = true }

    fun parseCommonSentences(rawJson: String): List<CommonSentenceEntry> {
        return runCatching {
            json.decodeFromString<List<CommonSentenceEntry>>(rawJson)
        }.getOrDefault(emptyList())
    }

    suspend fun seedIfEmpty(rawJson: String) = withContext(Dispatchers.Default) {
        val count = queries.countEntries().executeAsOne()
        if (count == 0L) {
            importJsonBatch(rawJson)
        }
    }

    suspend fun importJsonBatch(rawJson: String): Int = withContext(Dispatchers.Default) {
        val entries = json.decodeFromString<List<NajafiEntry>>(rawJson)
        database.transaction {
            entries.forEach { e ->
                queries.insertEntry(
                    id = e.id,
                    arabic_vocalized = e.arabicVocalized,
                    arabic_plain = stripDiacritics(e.arabicVocalized),
                    persian_translation = e.persianTranslation,
                    finglish_word = e.finglishWord,
                    example_vocalized = e.exampleVocalized,
                    example_finglish = e.exampleFinglish,
                    example_persian = e.examplePersian,
                    category = e.category,
                    phonetic_note = e.phoneticNote
                )
            }
        }
        entries.size
    }

    suspend fun getAllAlphabetical(): List<NajafiEntry> = withContext(Dispatchers.Default) {
        queries.selectAllEntriesAlphabetical().executeAsList().map { row ->
            NajafiEntry(
                id = row.id,
                arabicVocalized = row.arabic_vocalized,
                persianTranslation = row.persian_translation,
                finglishWord = row.finglish_word,
                exampleVocalized = row.example_vocalized,
                exampleFinglish = row.example_finglish,
                examplePersian = row.example_persian,
                category = row.category,
                phoneticNote = row.phonetic_note
            )
        }
    }

    private fun scoreFieldMatch(
        fieldValue: String,
        cleanedQuery: String,
        compactQuery: String,
        fuzzy: Boolean
    ): Int {
        val norm = stripDiacritics(fieldValue)
        if (norm.isEmpty()) return 0
        if (norm == cleanedQuery) return 100
        if (norm.startsWith(cleanedQuery)) return 85
        if (norm.contains(cleanedQuery)) return 65

        val compactField = norm.replace(" ", "")
        if (compactQuery.length >= 2) {
            if (compactField == compactQuery) return 92
            if (compactField.startsWith(compactQuery)) return 78
            if (compactField.contains(compactQuery)) return 58
        }

        if (!fuzzy || compactQuery.length < 2) return 0

        // Ordered subsequence fuzzy match (e.g. partial consonant skeleton or skipped vowels)
        var qi = 0
        var consecutive = 0
        var maxConsecutive = 0
        for (ch in compactField) {
            if (qi < compactQuery.length && ch == compactQuery[qi]) {
                qi++
                consecutive++
                if (consecutive > maxConsecutive) maxConsecutive = consecutive
            } else {
                consecutive = 0
            }
        }
        if (qi == compactQuery.length) {
            return (32 + maxConsecutive * 4).coerceAtMost(54)
        }

        // Edit-distance fallback for short single-word queries with minor typos
        if (compactQuery.length >= 3 && !cleanedQuery.contains(' ')) {
            val tokens = norm.split(' ')
            val maxAllowedDist = if (compactQuery.length >= 6) 2 else 1
            for (token in tokens) {
                if (token.length < 2) continue
                val dist = levenshteinBounded(compactQuery, token, maxAllowedDist)
                if (dist <= maxAllowedDist) {
                    return if (dist == 1) 44 else 30
                }
            }
        }

        return 0
    }

    private fun levenshteinBounded(a: String, b: String, maxDist: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDist) return maxDist + 1
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxDist) return maxDist + 1
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    suspend fun search(
        query: String,
        scope: SearchFieldScope = SearchFieldScope.ALL,
        fuzzy: Boolean = true
    ): List<NajafiEntry> =
        withContext(Dispatchers.Default) {
            val cleaned = stripDiacritics(query)
            if (cleaned.isEmpty()) return@withContext getAllAlphabetical()
            val compactQuery = cleaned.replace(" ", "")

            getAllAlphabetical().mapNotNull { entry ->
                var bestScore = 0
                if (scope == SearchFieldScope.ALL || scope == SearchFieldScope.WORD) {
                    bestScore = max(
                        bestScore,
                        max(
                            scoreFieldMatch(entry.arabicVocalized, cleaned, compactQuery, fuzzy) * 2,
                            (scoreFieldMatch(entry.finglishWord, cleaned, compactQuery, fuzzy) * 1.8).roundToInt()
                        )
                    )
                }
                if (scope == SearchFieldScope.ALL || scope == SearchFieldScope.MEANING) {
                    bestScore = max(
                        bestScore,
                        (scoreFieldMatch(entry.persianTranslation, cleaned, compactQuery, fuzzy) * 1.9).roundToInt()
                    )
                }
                if (scope == SearchFieldScope.ALL) {
                    bestScore = max(
                        bestScore,
                        max(
                            (scoreFieldMatch(entry.exampleVocalized, cleaned, compactQuery, fuzzy) * 0.9).roundToInt(),
                            max(
                                (scoreFieldMatch(entry.exampleFinglish, cleaned, compactQuery, fuzzy) * 0.85).roundToInt(),
                                (scoreFieldMatch(entry.examplePersian, cleaned, compactQuery, fuzzy) * 0.9).roundToInt()
                            )
                        )
                    )
                }
                if (bestScore > 0) entry to bestScore else null
            }
                .sortedByDescending { it.second }
                .map { it.first }
        }

    fun searchCommonSentences(
        items: List<CommonSentenceEntry>,
        query: String,
        category: String? = null
    ): List<CommonSentenceEntry> {
        val cleaned = stripDiacritics(query)
        val compactQuery = cleaned.replace(" ", "")
        return items.filter { item ->
            if (category != null && item.category != category) return@filter false
            if (cleaned.isEmpty()) return@filter true
            scoreFieldMatch(item.arabicVocalized, cleaned, compactQuery, true) > 0 ||
                scoreFieldMatch(item.persian, cleaned, compactQuery, true) > 0 ||
                scoreFieldMatch(item.finglish, cleaned, compactQuery, true) > 0 ||
                scoreFieldMatch(item.category, cleaned, compactQuery, false) > 0 ||
                (!item.note.isNullOrBlank() && scoreFieldMatch(item.note, cleaned, compactQuery, false) > 0)
        }
    }

    suspend fun getSettings(): SchedulerSettings = withContext(Dispatchers.Default) {
        val row = queries.selectSchedulerSettings().executeAsOneOrNull()
        if (row == null) {
            SchedulerSettings()
        } else {
            val hardDays = row.hard_multiplier.roundToInt().coerceIn(1, 15)
            val easyDays = if (row.easy_bonus < 2.0) 4 else row.easy_bonus.roundToInt().coerceIn(2, 30)
            SchedulerSettings(
                newCardsPerDay = row.new_cards_per_day.toInt().coerceIn(1, 50),
                intervalModifier = row.interval_modifier,
                hardIntervalDays = hardDays,
                easyIntervalDays = easyDays
            )
        }
    }

    suspend fun saveSettings(settings: SchedulerSettings) = withContext(Dispatchers.Default) {
        queries.upsertSchedulerSettings(
            new_cards_per_day = settings.newCardsPerDay.toLong(),
            interval_modifier = settings.intervalModifier,
            hard_multiplier = settings.hardIntervalDays.toDouble(),
            easy_bonus = settings.easyIntervalDays.toDouble()
        )
    }

    suspend fun getProgressMap(): Map<String, CardProgress> = withContext(Dispatchers.Default) {
        queries.selectAllProgress().executeAsList().associate { row ->
            row.entry_id to CardProgress(
                entryId = row.entry_id,
                state = CardState.fromStorageKey(row.status),
                intervalDays = row.interval_days.toInt(),
                easePercent = row.ease_percent.toInt(),
                dueDate = row.due_date,
                dueTimestampMs = row.due_timestamp_ms,
                learningStepIndex = row.learning_step_index.toInt(),
                reviewCount = row.repetitions.toInt(),
                lapses = row.lapses.toInt(),
                lastRating = row.last_rating?.let { name ->
                    ReviewRating.entries.firstOrNull { it.name == name }
                },
                introducedDate = row.introduced_date
            )
        }
    }

    suspend fun getQueueSnapshot(
        includeLearnAhead: Boolean = false,
        extraNewAllowance: Int = 0
    ): ReviewQueueSnapshot =
        withContext(Dispatchers.Default) {
            val today = AnkiScheduler.todayIso()
            val nowMs = AnkiScheduler.currentTimeMs()
            val settings = getSettings()
            val progressMap = getProgressMap()

            val learningAll = queries.selectLearningAndRelearningCards().executeAsList().map { row ->
                NajafiEntry(
                    id = row.id,
                    arabicVocalized = row.arabic_vocalized,
                    persianTranslation = row.persian_translation,
                    finglishWord = row.finglish_word,
                    exampleVocalized = row.example_vocalized,
                    exampleFinglish = row.example_finglish,
                    examplePersian = row.example_persian,
                    category = row.category,
                    phoneticNote = row.phonetic_note
                )
            }

            val learningDueNow = learningAll.filter { entry ->
                (progressMap[entry.id]?.dueTimestampMs ?: 0L) <= nowMs
            }
            val learningPending = learningAll.filter { entry ->
                (progressMap[entry.id]?.dueTimestampMs ?: 0L) > nowMs
            }

            val dueReview = queries.selectDueReviewCards(today).executeAsList().map { row ->
                NajafiEntry(
                    id = row.id,
                    arabicVocalized = row.arabic_vocalized,
                    persianTranslation = row.persian_translation,
                    finglishWord = row.finglish_word,
                    exampleVocalized = row.example_vocalized,
                    exampleFinglish = row.example_finglish,
                    examplePersian = row.example_persian,
                    category = row.category,
                    phoneticNote = row.phonetic_note
                )
            }

            val activity = queries.selectDailyActivityByDate(today).executeAsOneOrNull()
            val introducedToday = activity?.new_introduced_count?.toInt() ?: 0
            val totalNewQuota = settings.newCardsPerDay + max(0, extraNewAllowance)
            val remainingNew = (totalNewQuota - introducedToday).coerceAtLeast(0).toLong()

            val newCards = if (remainingNew > 0L) {
                queries.selectNewCards(remainingNew).executeAsList().map { row ->
                    NajafiEntry(
                        id = row.id,
                        arabicVocalized = row.arabic_vocalized,
                        persianTranslation = row.persian_translation,
                        finglishWord = row.finglish_word,
                        exampleVocalized = row.example_vocalized,
                        exampleFinglish = row.example_finglish,
                        examplePersian = row.example_persian,
                        category = row.category,
                        phoneticNote = row.phonetic_note
                    )
                }
            } else {
                emptyList()
            }

            val nextWaitMin = learningPending.firstOrNull()?.let { entry ->
                val targetMs = progressMap[entry.id]?.dueTimestampMs ?: nowMs
                max(1, ceil((targetMs - nowMs) / 60_000.0).toInt())
            }

            val readyQueue = if (includeLearnAhead) {
                learningDueNow + dueReview + newCards + learningPending
            } else {
                learningDueNow + dueReview + newCards
            }

            ReviewQueueSnapshot(
                readyQueue = readyQueue,
                pendingLearningQueue = learningPending,
                nextPendingWaitMinutes = nextWaitMin
            )
        }

    suspend fun submitReview(entryId: String, rating: ReviewRating) {
        submitReviewWithUndo(entryId, rating)
    }

    suspend fun submitReviewWithUndo(entryId: String, rating: ReviewRating): ReviewUndoSnapshot =
        withContext(Dispatchers.Default) {
            val today = AnkiScheduler.todayIso()
            val nowMs = AnkiScheduler.currentTimeMs()
            val settings = getSettings()
            val existingRow = queries.selectProgressById(entryId).executeAsOneOrNull()
            val existing = existingRow?.let { row ->
                CardProgress(
                    entryId = row.entry_id,
                    state = CardState.fromStorageKey(row.status),
                    intervalDays = row.interval_days.toInt(),
                    easePercent = row.ease_percent.toInt(),
                    dueDate = row.due_date,
                    dueTimestampMs = row.due_timestamp_ms,
                    learningStepIndex = row.learning_step_index.toInt(),
                    reviewCount = row.repetitions.toInt(),
                    lapses = row.lapses.toInt(),
                    lastRating = row.last_rating?.let { name ->
                        ReviewRating.entries.firstOrNull { it.name == name }
                    },
                    introducedDate = row.introduced_date
                )
            }
            val prevActivity = queries.selectDailyActivityByDate(today).executeAsOneOrNull()
            val undoSnapshot = ReviewUndoSnapshot(
                entryId = entryId,
                previousProgress = existing,
                previousReviewsCount = prevActivity?.reviews_count ?: 0L,
                previousNewCount = prevActivity?.new_introduced_count ?: 0L,
                previousAgainCount = prevActivity?.again_count ?: 0L,
                previousHardCount = prevActivity?.hard_count ?: 0L,
                previousGoodCount = prevActivity?.good_count ?: 0L,
                previousEasyCount = prevActivity?.easy_count ?: 0L,
                dateKey = today
            )

            val isNew = existing == null || existing.state == CardState.NEW
            val next = AnkiScheduler.scheduleNextCardState(
                existing = existing,
                entryId = entryId,
                rating = rating,
                settings = settings,
                todayIso = today,
                nowMs = nowMs
            )

            database.transaction {
                queries.upsertProgress(
                    entry_id = entryId,
                    status = next.state.storageKey,
                    interval_days = next.intervalDays.toLong(),
                    ease_percent = next.easePercent.toLong(),
                    due_date = next.dueDate,
                    due_timestamp_ms = next.dueTimestampMs,
                    learning_step_index = next.learningStepIndex.toLong(),
                    repetitions = next.reviewCount.toLong(),
                    lapses = next.lapses.toLong(),
                    last_rating = rating.name,
                    introduced_date = next.introducedDate
                )

                queries.upsertDailyActivity(
                    date = today,
                    reviews_count = (prevActivity?.reviews_count ?: 0L) + 1L,
                    new_introduced_count = (prevActivity?.new_introduced_count ?: 0L) + if (isNew) 1L else 0L,
                    again_count = (prevActivity?.again_count ?: 0L) + if (rating == ReviewRating.AGAIN) 1L else 0L,
                    hard_count = (prevActivity?.hard_count ?: 0L) + if (rating == ReviewRating.HARD) 1L else 0L,
                    good_count = (prevActivity?.good_count ?: 0L) + if (rating == ReviewRating.GOOD) 1L else 0L,
                    easy_count = (prevActivity?.easy_count ?: 0L) + if (rating == ReviewRating.EASY) 1L else 0L
                )
            }

            undoSnapshot
        }

    suspend fun undoLastReview(snapshot: ReviewUndoSnapshot) = withContext(Dispatchers.Default) {
        database.transaction {
            val prev = snapshot.previousProgress
            if (prev == null) {
                queries.upsertProgress(
                    entry_id = snapshot.entryId,
                    status = CardState.NEW.storageKey,
                    interval_days = 0L,
                    ease_percent = AnkiScheduler.DEFAULT_EASE_PERCENT.toLong(),
                    due_date = "",
                    due_timestamp_ms = 0L,
                    learning_step_index = 0L,
                    repetitions = 0L,
                    lapses = 0L,
                    last_rating = null,
                    introduced_date = ""
                )
            } else {
                queries.upsertProgress(
                    entry_id = snapshot.entryId,
                    status = prev.state.storageKey,
                    interval_days = prev.intervalDays.toLong(),
                    ease_percent = prev.easePercent.toLong(),
                    due_date = prev.dueDate,
                    due_timestamp_ms = prev.dueTimestampMs,
                    learning_step_index = prev.learningStepIndex.toLong(),
                    repetitions = prev.reviewCount.toLong(),
                    lapses = prev.lapses.toLong(),
                    last_rating = prev.lastRating?.name,
                    introduced_date = prev.introducedDate
                )
            }

            queries.upsertDailyActivity(
                date = snapshot.dateKey,
                reviews_count = snapshot.previousReviewsCount,
                new_introduced_count = snapshot.previousNewCount,
                again_count = snapshot.previousAgainCount,
                hard_count = snapshot.previousHardCount,
                good_count = snapshot.previousGoodCount,
                easy_count = snapshot.previousEasyCount
            )
        }
    }

    suspend fun getLast7DaysTrend(): List<DailyReviewTrendPoint> = withContext(Dispatchers.Default) {
        val today = AnkiScheduler.todayIso()
        val activityByDate = queries.selectAllDailyActivity().executeAsList().associateBy { it.date }
        (6 downTo 0).map { offset ->
            val dateIso = AnkiScheduler.addDaysToIso(today, -offset)
            val row = activityByDate[dateIso]
            val weekdayLabel = when (LocalDate.parse(dateIso).dayOfWeek) {
                DayOfWeek.SATURDAY -> "شنبه"
                DayOfWeek.SUNDAY -> "۱شنبه"
                DayOfWeek.MONDAY -> "۲شنبه"
                DayOfWeek.TUESDAY -> "۳شنبه"
                DayOfWeek.WEDNESDAY -> "۴شنبه"
                DayOfWeek.THURSDAY -> "۵شنبه"
                DayOfWeek.FRIDAY -> "جمعه"
                else -> dateIso.takeLast(5)
            }
            DailyReviewTrendPoint(
                dateIso = dateIso,
                labelFa = if (offset == 0) "امروز" else weekdayLabel,
                reviewsCount = row?.reviews_count?.toInt() ?: 0,
                newIntroducedCount = row?.new_introduced_count?.toInt() ?: 0
            )
        }
    }

    suspend fun getStatsSummary(extraNewAllowance: Int = 0): ReviewStatsSummary = withContext(Dispatchers.Default) {
        val today = AnkiScheduler.todayIso()
        val nowMs = AnkiScheduler.currentTimeMs()
        val settings = getSettings()
        val totalWords = queries.countEntries().executeAsOne().toInt()
        val progressList = queries.selectAllProgress().executeAsList()

        val learningCards = progressList.count { CardState.fromStorageKey(it.status) == CardState.LEARNING }
        val reviewCards = progressList.count { CardState.fromStorageKey(it.status) == CardState.REVIEW }
        val relearningCards = progressList.count { CardState.fromStorageKey(it.status) == CardState.RELEARNING }
        val startedNonNew = learningCards + reviewCards + relearningCards
        val newCards = (totalWords - startedNonNew).coerceAtLeast(0)

        val dueReviewCount = progressList.count {
            CardState.fromStorageKey(it.status) == CardState.REVIEW && it.due_date <= today
        }
        val learningDueNow = progressList.count {
            val st = CardState.fromStorageKey(it.status)
            (st == CardState.LEARNING || st == CardState.RELEARNING) && it.due_timestamp_ms <= nowMs
        }
        val learningPending = progressList.count {
            val st = CardState.fromStorageKey(it.status)
            (st == CardState.LEARNING || st == CardState.RELEARNING) && it.due_timestamp_ms > nowMs
        }

        val allActivity = queries.selectAllDailyActivity().executeAsList()
        val todayActivity = allActivity.firstOrNull { it.date == today }
        val introducedToday = todayActivity?.new_introduced_count?.toInt() ?: 0
        val newRemaining = (settings.newCardsPerDay + max(0, extraNewAllowance) - introducedToday)
            .coerceAtLeast(0)
            .coerceAtMost(newCards)

        val totalReviews = progressList.sumOf { it.repetitions.toInt() }
        val totalAgain = allActivity.sumOf { it.again_count.toInt() }
        val totalPassed = allActivity.sumOf { (it.hard_count + it.good_count + it.easy_count).toInt() }
        val totalLogged = totalAgain + totalPassed
        val retentionRate = if (totalLogged > 0) ((totalPassed.toDouble() / totalLogged) * 100.0).roundToInt() else 100
        val avgEasePercent = if (progressList.isNotEmpty()) {
            (progressList.sumOf { it.ease_percent.toInt() }.toDouble() / progressList.size).roundToInt()
        } else {
            AnkiScheduler.DEFAULT_EASE_PERCENT
        }

        ReviewStatsSummary(
            totalWords = totalWords,
            newCards = newCards,
            learningCards = learningCards,
            reviewCards = reviewCards,
            relearningCards = relearningCards,
            dueToday = dueReviewCount + learningDueNow,
            learningPendingCount = learningPending,
            newRemainingToday = newRemaining,
            totalReviews = totalReviews,
            reviewedToday = todayActivity?.reviews_count?.toInt() ?: 0,
            retentionRatePercent = retentionRate,
            avgEasePercent = avgEasePercent
        )
    }

    private fun stripDiacritics(input: String): String {
        return input
            .lowercase()
            .replace(Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]"), "")
            .replace("\u200C", " ")
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ٱ", "ا")
            .replace("ي", "ی")
            .replace("ى", "ی")
            .replace("ئ", "ی")
            .replace("ك", "ک")
            .replace("ة", "ه")
            .replace("ۀ", "ه")
            .replace("ؤ", "و")
            .replace("ā", "a")
            .replace("ē", "e")
            .replace("ī", "i")
            .replace("ō", "o")
            .replace("ū", "u")
            .replace("ḥ", "h")
            .replace("ṣ", "s")
            .replace("ṭ", "t")
            .replace("ḍ", "d")
            .replace("ẓ", "z")
            .replace("‘", "'")
            .replace("’", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
