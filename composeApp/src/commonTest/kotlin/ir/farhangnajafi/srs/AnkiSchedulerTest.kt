package ir.farhangnajafi.srs

import ir.farhangnajafi.model.CardProgress
import ir.farhangnajafi.model.CardState
import ir.farhangnajafi.model.ReviewRating
import ir.farhangnajafi.model.SchedulerSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class AnkiSchedulerTest {
    private val defaultSettings = SchedulerSettings()

    @Test
    fun learningStepsDoNotPunishEaseAndGraduateAtDefault250() {
        val t0 = 1_700_000_000_000L
        val today = "2026-11-15"

        val step0Again = AnkiScheduler.scheduleNextCardState(
            existing = null,
            entryId = "njf-001",
            rating = ReviewRating.AGAIN,
            settings = defaultSettings,
            todayIso = today,
            nowMs = t0
        )
        assertEquals(CardState.LEARNING, step0Again.state)
        assertEquals(250, step0Again.easePercent)
        assertEquals(0, step0Again.learningStepIndex)
        assertEquals(t0 + 60_000L, step0Again.dueTimestampMs)

        val step1Good = AnkiScheduler.scheduleNextCardState(
            existing = step0Again,
            entryId = "njf-001",
            rating = ReviewRating.GOOD,
            settings = defaultSettings,
            todayIso = today,
            nowMs = t0 + 60_000L
        )
        assertEquals(CardState.LEARNING, step1Good.state)
        assertEquals(1, step1Good.learningStepIndex)
        assertEquals(250, step1Good.easePercent)

        val graduated = AnkiScheduler.scheduleNextCardState(
            existing = step1Good,
            entryId = "njf-001",
            rating = ReviewRating.GOOD,
            settings = defaultSettings,
            todayIso = today,
            nowMs = t0 + 700_000L
        )
        assertEquals(CardState.REVIEW, graduated.state)
        assertEquals(1, graduated.intervalDays)
        assertEquals(250, graduated.easePercent)
        assertEquals("2026-11-16", graduated.dueDate)
    }

    @Test
    fun reviewProgressionFollows1dTo6dTo15dTo38d() {
        val t0 = 1_700_000_000_000L
        val day0 = "2026-11-15"

        var card = AnkiScheduler.scheduleNextCardState(null, "njf-002", ReviewRating.GOOD, defaultSettings, day0, t0)
        card = AnkiScheduler.scheduleNextCardState(card, "njf-002", ReviewRating.GOOD, defaultSettings, day0, t0 + 600_000L)
        assertEquals(1, card.intervalDays)

        card = AnkiScheduler.scheduleNextCardState(card, "njf-002", ReviewRating.GOOD, defaultSettings, card.dueDate)
        assertEquals(6, card.intervalDays)

        card = AnkiScheduler.scheduleNextCardState(card, "njf-002", ReviewRating.GOOD, defaultSettings, card.dueDate)
        assertEquals(15, card.intervalDays)

        card = AnkiScheduler.scheduleNextCardState(card, "njf-002", ReviewRating.GOOD, defaultSettings, card.dueDate)
        assertEquals(38, card.intervalDays)
        assertEquals(5, card.reviewCount)
    }

    @Test
    fun easeFactorChangesAndFloorAndRelearningProtectionWorkCorrectly() {
        val reviewCard = CardProgress(
            entryId = "njf-003",
            state = CardState.REVIEW,
            intervalDays = 10,
            easePercent = 140,
            dueDate = "2026-11-15",
            reviewCount = 3,
            lapses = 0
        )

        val lapsed = AnkiScheduler.scheduleNextCardState(reviewCard, "njf-003", ReviewRating.AGAIN, defaultSettings, "2026-11-15")
        assertEquals(CardState.RELEARNING, lapsed.state)
        assertEquals(130, lapsed.easePercent)
        assertEquals(1, lapsed.intervalDays)
        assertEquals(1, lapsed.lapses)

        // Again inside Relearning must not reduce ease factor below 130 or increment lapses
        val repeatedRelearn = AnkiScheduler.scheduleNextCardState(lapsed, "njf-003", ReviewRating.AGAIN, defaultSettings, "2026-11-15")
        assertEquals(CardState.RELEARNING, repeatedRelearn.state)
        assertEquals(130, repeatedRelearn.easePercent)
        assertEquals(1, repeatedRelearn.lapses)
    }

    @Test
    fun delayAndCustomMultipliersCalculateExactIntervals() {
        val overdue = CardProgress(
            entryId = "njf-004",
            state = CardState.REVIEW,
            intervalDays = 10,
            easePercent = 250,
            dueDate = "2026-11-11",
            reviewCount = 4
        )
        val settings = SchedulerSettings(
            newCardsPerDay = 20,
            intervalModifier = 1.5,
            hardIntervalDays = 2,
            easyIntervalDays = 5
        )
        val previews = AnkiScheduler.previewAllRatings(overdue, settings, "2026-11-15")
        assertEquals(20, previews[ReviewRating.HARD]?.nextIntervalDays)
        assertEquals(45, previews[ReviewRating.GOOD]?.nextIntervalDays)
        assertEquals(74, previews[ReviewRating.EASY]?.nextIntervalDays)
    }
}
