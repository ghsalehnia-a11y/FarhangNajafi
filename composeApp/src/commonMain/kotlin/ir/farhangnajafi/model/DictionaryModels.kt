package ir.farhangnajafi.model

import kotlinx.serialization.Serializable

@Serializable
data class NajafiEntry(
    val id: String,
    val arabicVocalized: String,
    val persianTranslation: String,
    val finglishWord: String,
    val exampleVocalized: String,
    val exampleFinglish: String,
    val examplePersian: String,
    val category: String,
    val phoneticNote: String? = null
)

@Serializable
data class CommonSentenceEntry(
    val id: String,
    val arabicVocalized: String,
    val finglish: String,
    val persian: String,
    val category: String,
    val note: String? = null
)

enum class SearchFieldScope(val labelFa: String) {
    ALL("همه بخش‌ها"),
    WORD("واژه عربی"),
    MEANING("ترجمه فارسی")
}

enum class CardState(val storageKey: String, val labelFa: String) {
    NEW("new", "جدید"),
    LEARNING("learning", "در حال یادگیری"),
    REVIEW("review", "مرور دوره‌ای"),
    RELEARNING("relearning", "بازآموزی");

    companion object {
        fun fromStorageKey(value: String): CardState = when (value.lowercase()) {
            "learning" -> LEARNING
            "review", "learned" -> REVIEW
            "relearning" -> RELEARNING
            else -> NEW
        }
    }
}

enum class ReviewRating(val labelFa: String) {
    AGAIN("دوباره"),
    HARD("سخت"),
    GOOD("خوب"),
    EASY("آسان")
}

data class CardProgress(
    val entryId: String,
    val state: CardState,
    val intervalDays: Int,
    /** Stored as integer percent (250 = 2.5x, min 130 = 1.3x) to avoid floating-point drift. */
    val easePercent: Int = 250,
    val dueDate: String,
    val dueTimestampMs: Long = 0L,
    val learningStepIndex: Int = 0,
    val reviewCount: Int = 0,
    val lapses: Int = 0,
    val lastRating: ReviewRating? = null,
    val introducedDate: String = ""
) {
    val easeFactor: Double
        get() = easePercent / 100.0
}

enum class AppThemeMode(val labelFa: String, val isCustom: Boolean = false, val isDark: Boolean = false) {
    CLASSIC("تم کلاسیک نجفی", isCustom = false, isDark = false),
    DARK("تم تیره مدرن", isCustom = false, isDark = true),
    LIGHT("تم روشن کریستالی", isCustom = false, isDark = false),
    NAJAF_GOLD("آفتاب و طلایی نجف", isCustom = true, isDark = false),
    OLIVE_GARDEN("بهار زمرد و نعنا", isCustom = true, isDark = false),
    ROYAL_INDIGO("شب ستاره‌ای نیلگون", isCustom = true, isDark = true),
    ROSE_CLAY("گل‌بهی و مرجانی شاد", isCustom = true, isDark = false)
}

data class SchedulerSettings(
    val newCardsPerDay: Int = 20,
    val intervalModifier: Double = 1.0,
    val hardIntervalDays: Int = 1,
    val easyIntervalDays: Int = 4,
    val themeMode: AppThemeMode = AppThemeMode.CLASSIC,
    val accentOverrideHex: String? = null,
    val autoThemeByTime: Boolean = false,
    val autoDayTheme: AppThemeMode = AppThemeMode.CLASSIC,
    val autoNightTheme: AppThemeMode = AppThemeMode.DARK
)

data class DailyReviewTrendPoint(
    val dateIso: String,
    val labelFa: String,
    val reviewsCount: Int,
    val newIntroducedCount: Int
)

data class ReviewUndoSnapshot(
    val entryId: String,
    val previousProgress: CardProgress?,
    val previousReviewsCount: Long,
    val previousNewCount: Long,
    val previousAgainCount: Long,
    val previousHardCount: Long,
    val previousGoodCount: Long,
    val previousEasyCount: Long,
    val dateKey: String
)

data class IntervalPreview(
    val rating: ReviewRating,
    val isMinutes: Boolean,
    val value: Int,
    val displayFa: String,
    val nextState: CardState,
    val nextIntervalDays: Int,
    val nextEasePercent: Int,
    val nextLearningStepIndex: Int
)

data class ReviewQueueSnapshot(
    val readyQueue: List<NajafiEntry>,
    val pendingLearningQueue: List<NajafiEntry>,
    val nextPendingWaitMinutes: Int?
)

data class ReviewStatsSummary(
    val totalWords: Int,
    val newCards: Int,
    val learningCards: Int,
    val reviewCards: Int,
    val relearningCards: Int,
    val dueToday: Int,
    val learningPendingCount: Int,
    val newRemainingToday: Int,
    val totalReviews: Int,
    val reviewedToday: Int,
    val retentionRatePercent: Int,
    val avgEasePercent: Int
)
