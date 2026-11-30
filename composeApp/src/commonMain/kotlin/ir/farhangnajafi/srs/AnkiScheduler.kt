package ir.farhangnajafi.srs

import ir.farhangnajafi.model.CardProgress
import ir.farhangnajafi.model.CardState
import ir.farhangnajafi.model.IntervalPreview
import ir.farhangnajafi.model.ReviewRating
import ir.farhangnajafi.model.SchedulerSettings
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.max
import kotlin.math.roundToInt

object AnkiScheduler {
    const val DEFAULT_NEW_CARDS_PER_DAY = 20
    const val DEFAULT_EASE_PERCENT = 250
    const val MIN_EASE_PERCENT = 130
    val LEARNING_STEPS_MINUTES = listOf(1, 10)
    const val RELEARNING_DELAY_MINUTES = 10
    const val GRADUATING_INTERVAL_DAYS = 1
    const val SECOND_STEP_GOOD_DAYS = 6
    const val EASY_GRADUATING_INTERVAL_DAYS = 4

    fun currentTimeMs(): Long = Clock.System.now().toEpochMilliseconds()

    fun todayIso(): String {
        return Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .toString()
    }

    fun currentHourLocal(): Int {
        return Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .hour
    }

    fun addDaysToIso(baseDateIso: String, days: Int): String {
        val date = LocalDate.parse(baseDateIso)
        return date.plus(DatePeriod(days = days)).toString()
    }

    fun daysBetweenIso(fromDateIso: String, toDateIso: String): Int {
        val from = LocalDate.parse(fromDateIso)
        val to = LocalDate.parse(toDateIso)
        return from.daysUntil(to)
    }

    fun startOfDayMs(dateIso: String): Long {
        return LocalDate.parse(dateIso)
            .atStartOfDayIn(TimeZone.currentSystemDefault())
            .toEpochMilliseconds()
    }

    fun formatIntervalFa(isMinutes: Boolean, value: Int): String {
        return if (isMinutes) "$value دقیقه" else "$value روز"
    }

    fun previewRatingOutcome(
        existing: CardProgress?,
        rating: ReviewRating,
        settings: SchedulerSettings = SchedulerSettings(),
        todayIso: String = todayIso()
    ): IntervalPreview {
        val m = if (settings.intervalModifier > 0.0) settings.intervalModifier else 1.0
        val hardDaysSetting = settings.hardIntervalDays.coerceIn(1, 15)
        val easyDaysSetting = settings.easyIntervalDays.coerceIn(2, 30)
        val m1 = 1.0 + minOf(0.6, hardDaysSetting * 0.15)
        val m4 = 1.0 + minOf(1.0, maxOf(0.15, (easyDaysSetting - 1) * 0.1))

        val currentState = existing?.state ?: CardState.NEW
        val currentEasePercent = max(MIN_EASE_PERCENT, existing?.easePercent ?: DEFAULT_EASE_PERCENT)
        val f = currentEasePercent / 100.0
        val currentStep = existing?.learningStepIndex ?: 0

        // Phase 1A: New / Learning phase
        if (currentState == CardState.NEW || currentState == CardState.LEARNING) {
            val step0Min = LEARNING_STEPS_MINUTES[0]

            return when (rating) {
                ReviewRating.AGAIN -> IntervalPreview(
                    rating = rating,
                    isMinutes = true,
                    value = step0Min,
                    displayFa = formatIntervalFa(true, step0Min),
                    nextState = CardState.LEARNING,
                    nextIntervalDays = 0,
                    nextEasePercent = currentEasePercent,
                    nextLearningStepIndex = 0
                )
                ReviewRating.HARD -> {
                    val hardDays = max(1, (hardDaysSetting * m).roundToInt())
                    IntervalPreview(
                        rating = rating,
                        isMinutes = false,
                        value = hardDays,
                        displayFa = formatIntervalFa(false, hardDays),
                        nextState = CardState.LEARNING,
                        nextIntervalDays = hardDays,
                        nextEasePercent = currentEasePercent,
                        nextLearningStepIndex = currentStep
                    )
                }
                ReviewRating.GOOD -> {
                    if (currentStep < LEARNING_STEPS_MINUTES.lastIndex) {
                        val nextStep = currentStep + 1
                        val minutes = LEARNING_STEPS_MINUTES[nextStep]
                        IntervalPreview(
                            rating = rating,
                            isMinutes = true,
                            value = minutes,
                            displayFa = formatIntervalFa(true, minutes),
                            nextState = CardState.LEARNING,
                            nextIntervalDays = 0,
                            nextEasePercent = currentEasePercent,
                            nextLearningStepIndex = nextStep
                        )
                    } else {
                        val gradDays = max(1, (GRADUATING_INTERVAL_DAYS * m).roundToInt())
                        IntervalPreview(
                            rating = rating,
                            isMinutes = false,
                            value = gradDays,
                            displayFa = formatIntervalFa(false, gradDays),
                            nextState = CardState.REVIEW,
                            nextIntervalDays = gradDays,
                            nextEasePercent = DEFAULT_EASE_PERCENT,
                            nextLearningStepIndex = 0
                        )
                    }
                }
                ReviewRating.EASY -> {
                    val easyGradDays = max(2, (easyDaysSetting * m).roundToInt())
                    IntervalPreview(
                        rating = rating,
                        isMinutes = false,
                        value = easyGradDays,
                        displayFa = formatIntervalFa(false, easyGradDays),
                        nextState = CardState.REVIEW,
                        nextIntervalDays = easyGradDays,
                        nextEasePercent = DEFAULT_EASE_PERCENT,
                        nextLearningStepIndex = 0
                    )
                }
            }
        }

        // Phase 1B: Relearning phase (Again does NOT reduce ease factor)
        if (currentState == CardState.RELEARNING) {
            val baseInterval = max(1, existing?.intervalDays ?: 1)
            return when (rating) {
                ReviewRating.AGAIN -> IntervalPreview(
                    rating = rating,
                    isMinutes = true,
                    value = RELEARNING_DELAY_MINUTES,
                    displayFa = formatIntervalFa(true, RELEARNING_DELAY_MINUTES),
                    nextState = CardState.RELEARNING,
                    nextIntervalDays = baseInterval,
                    nextEasePercent = currentEasePercent,
                    nextLearningStepIndex = 0
                )
                ReviewRating.HARD -> {
                    val hardDays = max(1, (hardDaysSetting * m).roundToInt())
                    IntervalPreview(
                        rating = rating,
                        isMinutes = false,
                        value = hardDays,
                        displayFa = formatIntervalFa(false, hardDays),
                        nextState = CardState.RELEARNING,
                        nextIntervalDays = hardDays,
                        nextEasePercent = currentEasePercent,
                        nextLearningStepIndex = 0
                    )
                }
                ReviewRating.GOOD -> IntervalPreview(
                    rating = rating,
                    isMinutes = false,
                    value = baseInterval,
                    displayFa = formatIntervalFa(false, baseInterval),
                    nextState = CardState.REVIEW,
                    nextIntervalDays = baseInterval,
                    nextEasePercent = currentEasePercent,
                    nextLearningStepIndex = 0
                )
                ReviewRating.EASY -> {
                    val easyDays = max(2, (easyDaysSetting * m).roundToInt())
                    IntervalPreview(
                        rating = rating,
                        isMinutes = false,
                        value = easyDays,
                        displayFa = formatIntervalFa(false, easyDays),
                        nextState = CardState.REVIEW,
                        nextIntervalDays = easyDays,
                        nextEasePercent = currentEasePercent,
                        nextLearningStepIndex = 0
                    )
                }
            }
        }

        // Phase 2: Review phase (graduated SM-2 multiplicative progression + day-based Hard/Easy floors)
        val i = max(1, existing?.intervalDays ?: 1)
        val d = max(0, daysBetweenIso(existing?.dueDate ?: todayIso, todayIso))

        val iHard = maxOf(i + 1, hardDaysSetting, (i * m1 * m).roundToInt())
        val iGood = if (i == 1) {
            max(iHard + 1, ((SECOND_STEP_GOOD_DAYS + d / 2.0) * m).roundToInt())
        } else {
            max(iHard + 1, ((i + d / 2.0) * f * m).roundToInt())
        }
        val iEasy = if (i == 1) {
            maxOf(
                iGood + 1,
                easyDaysSetting,
                ((SECOND_STEP_GOOD_DAYS + d) * m * m4).roundToInt(),
                ((i + d) * f * m * m4).roundToInt()
            )
        } else {
            maxOf(iGood + 1, easyDaysSetting, ((i + d) * f * m * m4).roundToInt())
        }

        return when (rating) {
            ReviewRating.AGAIN -> {
                val nextEase = max(MIN_EASE_PERCENT, currentEasePercent - 20)
                IntervalPreview(
                    rating = rating,
                    isMinutes = true,
                    value = RELEARNING_DELAY_MINUTES,
                    displayFa = "${formatIntervalFa(true, RELEARNING_DELAY_MINUTES)} (${formatIntervalFa(false, 1)})",
                    nextState = CardState.RELEARNING,
                    nextIntervalDays = 1,
                    nextEasePercent = nextEase,
                    nextLearningStepIndex = 0
                )
            }
            ReviewRating.HARD -> {
                val nextEase = max(MIN_EASE_PERCENT, currentEasePercent - 15)
                IntervalPreview(
                    rating = rating,
                    isMinutes = false,
                    value = iHard,
                    displayFa = formatIntervalFa(false, iHard),
                    nextState = CardState.REVIEW,
                    nextIntervalDays = iHard,
                    nextEasePercent = nextEase,
                    nextLearningStepIndex = 0
                )
            }
            ReviewRating.GOOD -> IntervalPreview(
                rating = rating,
                isMinutes = false,
                value = iGood,
                displayFa = formatIntervalFa(false, iGood),
                nextState = CardState.REVIEW,
                nextIntervalDays = iGood,
                nextEasePercent = currentEasePercent,
                nextLearningStepIndex = 0
            )
            ReviewRating.EASY -> {
                val nextEase = currentEasePercent + 15
                IntervalPreview(
                    rating = rating,
                    isMinutes = false,
                    value = iEasy,
                    displayFa = formatIntervalFa(false, iEasy),
                    nextState = CardState.REVIEW,
                    nextIntervalDays = iEasy,
                    nextEasePercent = nextEase,
                    nextLearningStepIndex = 0
                )
            }
        }
    }

    fun previewAllRatings(
        existing: CardProgress?,
        settings: SchedulerSettings = SchedulerSettings(),
        todayIso: String = todayIso()
    ): Map<ReviewRating, IntervalPreview> =
        ReviewRating.entries.associateWith { previewRatingOutcome(existing, it, settings, todayIso) }

    fun scheduleNextCardState(
        existing: CardProgress?,
        entryId: String,
        rating: ReviewRating,
        settings: SchedulerSettings = SchedulerSettings(),
        todayIso: String = todayIso(),
        nowMs: Long = currentTimeMs()
    ): CardProgress {
        val outcome = previewRatingOutcome(existing, rating, settings, todayIso)
        val currentState = existing?.state ?: CardState.NEW
        val prevReviews = existing?.reviewCount ?: 0
        val prevLapses = existing?.lapses ?: 0
        val isReviewLapse = currentState == CardState.REVIEW && rating == ReviewRating.AGAIN

        val dueDate: String
        val dueTimestampMs: Long
        if (outcome.nextState == CardState.LEARNING || outcome.nextState == CardState.RELEARNING) {
            if (!outcome.isMinutes) {
                dueDate = addDaysToIso(todayIso, outcome.value)
                dueTimestampMs = startOfDayMs(dueDate)
            } else {
                dueTimestampMs = nowMs + outcome.value * 60_000L
                dueDate = if (outcome.nextState == CardState.RELEARNING) {
                    addDaysToIso(todayIso, outcome.nextIntervalDays)
                } else {
                    todayIso
                }
            }
        } else {
            dueDate = addDaysToIso(todayIso, outcome.nextIntervalDays)
            dueTimestampMs = startOfDayMs(dueDate)
        }

        return CardProgress(
            entryId = entryId,
            state = outcome.nextState,
            intervalDays = outcome.nextIntervalDays,
            easePercent = outcome.nextEasePercent,
            dueDate = dueDate,
            dueTimestampMs = dueTimestampMs,
            learningStepIndex = outcome.nextLearningStepIndex,
            reviewCount = prevReviews + 1,
            lapses = if (isReviewLapse) prevLapses + 1 else prevLapses,
            lastRating = rating,
            introducedDate = existing?.introducedDate?.ifBlank { todayIso } ?: todayIso
        )
    }
}
