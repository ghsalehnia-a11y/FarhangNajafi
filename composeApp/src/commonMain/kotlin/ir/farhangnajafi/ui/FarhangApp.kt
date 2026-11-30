package ir.farhangnajafi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.farhangnajafi.audio.SentenceAudioPlayer
import ir.farhangnajafi.data.DictionaryRepository
import ir.farhangnajafi.model.AppThemeMode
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

enum class KmpScreen { HOME, REVIEW, SENTENCES, DICTIONARY, STATS, SETTINGS }

@Composable
fun FarhangApp(
    repository: DictionaryRepository,
    initialJsonSeed: String,
    audioPlayer: SentenceAudioPlayer? = null,
    commonSentencesSeedJson: String = "[]"
) {
    DisposableEffect(audioPlayer) {
        onDispose {
            audioPlayer?.release()
        }
    }

    val scope = rememberCoroutineScope()
    var currentScreen by remember { mutableStateOf(KmpScreen.HOME) }
    var stats by remember {
        mutableStateOf(
            ReviewStatsSummary(
                totalWords = 0,
                newCards = 0,
                learningCards = 0,
                reviewCards = 0,
                relearningCards = 0,
                dueToday = 0,
                learningPendingCount = 0,
                newRemainingToday = 0,
                totalReviews = 0,
                reviewedToday = 0,
                retentionRatePercent = 100,
                avgEasePercent = 250
            )
        )
    }
    var weeklyTrend by remember { mutableStateOf<List<DailyReviewTrendPoint>>(emptyList()) }
    var queueSnapshot by remember {
        mutableStateOf(ReviewQueueSnapshot(emptyList(), emptyList(), null))
    }
    var progressMap by remember { mutableStateOf<Map<String, CardProgress>>(emptyMap()) }
    var settings by remember { mutableStateOf(SchedulerSettings()) }
    var extraNewAllowance by remember { mutableStateOf(0) }
    var includeLearnAhead by remember { mutableStateOf(false) }
    var reviewHistory by remember { mutableStateOf<List<ReviewUndoSnapshot>>(emptyList()) }
    var pinnedUndoCardId by remember { mutableStateOf<String?>(null) }

    var dictionary by remember { mutableStateOf<List<NajafiEntry>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchScope by remember { mutableStateOf(SearchFieldScope.ALL) }
    var fuzzySearch by remember { mutableStateOf(true) }
    var selectedEntry by remember { mutableStateOf<NajafiEntry?>(null) }

    val allCommonSentences = remember(commonSentencesSeedJson) {
        repository.parseCommonSentences(commonSentencesSeedJson)
    }
    var sentenceQuery by remember { mutableStateOf("") }
    var selectedSentenceCategory by remember { mutableStateOf<String?>(null) }
    var bookmarkedSentenceIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var onlyBookmarkedSentences by remember { mutableStateOf(false) }

    var currentHour by remember { mutableStateOf(AnkiScheduler.currentHourLocal()) }

    LaunchedEffect(settings.autoThemeByTime) {
        currentHour = AnkiScheduler.currentHourLocal()
        if (settings.autoThemeByTime) {
            while (true) {
                delay(60_000L)
                currentHour = AnkiScheduler.currentHourLocal()
            }
        }
    }

    val isDaytime = currentHour in 6 until 18
    val effectiveThemeMode = if (settings.autoThemeByTime) {
        if (isDaytime) settings.autoDayTheme else settings.autoNightTheme
    } else {
        settings.themeMode
    }

    suspend fun refreshAll() {
        val preservedTheme = settings.themeMode
        val preservedAccent = settings.accentOverrideHex
        val preservedAuto = settings.autoThemeByTime
        val preservedDay = settings.autoDayTheme
        val preservedNight = settings.autoNightTheme
        settings = repository.getSettings().copy(
            themeMode = preservedTheme,
            accentOverrideHex = preservedAccent,
            autoThemeByTime = preservedAuto,
            autoDayTheme = preservedDay,
            autoNightTheme = preservedNight
        )
        progressMap = repository.getProgressMap()
        stats = repository.getStatsSummary(extraNewAllowance = extraNewAllowance)
        weeklyTrend = repository.getLast7DaysTrend()
        queueSnapshot = repository.getQueueSnapshot(
            includeLearnAhead = includeLearnAhead,
            extraNewAllowance = extraNewAllowance
        )
        dictionary = if (searchQuery.isBlank()) {
            repository.getAllAlphabetical()
        } else {
            repository.search(searchQuery, searchScope, fuzzySearch)
        }
    }

    LaunchedEffect(Unit) {
        repository.seedIfEmpty(initialJsonSeed)
        refreshAll()
    }

    LaunchedEffect(currentScreen, includeLearnAhead, extraNewAllowance) {
        if (currentScreen == KmpScreen.REVIEW) {
            while (true) {
                delay(10_000L)
                queueSnapshot = repository.getQueueSnapshot(
                    includeLearnAhead = includeLearnAhead,
                    extraNewAllowance = extraNewAllowance
                )
            }
        }
    }

    val displaySnapshot = remember(queueSnapshot, pinnedUndoCardId, dictionary) {
        val pinnedId = pinnedUndoCardId
        if (pinnedId == null) {
            queueSnapshot
        } else {
            val pinnedEntry =
                queueSnapshot.readyQueue.firstOrNull { it.id == pinnedId }
                    ?: dictionary.firstOrNull { it.id == pinnedId }
            if (pinnedEntry == null) {
                queueSnapshot
            } else {
                queueSnapshot.copy(
                    readyQueue = listOf(pinnedEntry) + queueSnapshot.readyQueue.filter { it.id != pinnedId }
                )
            }
        }
    }

    val unseenRemainingCount = (stats.newCards - stats.newRemainingToday).coerceAtLeast(0)

    FarhangNajafiTheme(
        themeMode = effectiveThemeMode,
        accentOverrideHex = settings.accentOverrideHex
    ) {
        Scaffold(
            containerColor = NajafiColors.Background,
            bottomBar = {
                NavigationBar(
                    containerColor = NajafiColors.Surface,
                    tonalElevation = 4.dp
                ) {
                    NavigationBarItem(
                        selected = currentScreen == KmpScreen.REVIEW,
                        onClick = {
                            scope.launch {
                                includeLearnAhead = false
                                refreshAll()
                                currentScreen = KmpScreen.REVIEW
                            }
                        },
                        icon = { Icon(Icons.Default.PlayArrow, contentDescription = "مرور") },
                        label = { Text("مرور", fontSize = 10.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == KmpScreen.SENTENCES,
                        onClick = {
                            audioPlayer?.stop()
                            currentScreen = KmpScreen.SENTENCES
                        },
                        icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = "جملات پرکاربرد") },
                        label = { Text("جملات پرکاربرد", fontSize = 10.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == KmpScreen.DICTIONARY,
                        onClick = {
                            audioPlayer?.stop()
                            currentScreen = KmpScreen.DICTIONARY
                        },
                        icon = { Icon(Icons.Default.Book, contentDescription = "واژه‌نامه") },
                        label = { Text("واژه‌نامه", fontSize = 10.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == KmpScreen.STATS,
                        onClick = {
                            audioPlayer?.stop()
                            scope.launch {
                                refreshAll()
                                currentScreen = KmpScreen.STATS
                            }
                        },
                        icon = { Icon(Icons.Default.BarChart, contentDescription = "آمار") },
                        label = { Text("آمار", fontSize = 10.sp, maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = currentScreen == KmpScreen.SETTINGS,
                        onClick = {
                            audioPlayer?.stop()
                            currentScreen = KmpScreen.SETTINGS
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "تنظیمات") },
                        label = { Text("تنظیمات", fontSize = 10.sp, maxLines = 1) }
                    )
                }
            }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("فرهنگ نجفی", style = MaterialTheme.typography.headlineMedium, color = NajafiColors.Accent)
                    if (currentScreen != KmpScreen.HOME) {
                        TextButton(onClick = {
                            audioPlayer?.stop()
                            includeLearnAhead = false
                            currentScreen = KmpScreen.HOME
                        }) {
                            Text("صفحه اصلی")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                when (currentScreen) {
                    KmpScreen.HOME -> {
                        HomeScreen(
                            stats = stats,
                            sentencesCount = allCommonSentences.size,
                            onStartReview = {
                                scope.launch {
                                    includeLearnAhead = false
                                    refreshAll()
                                    currentScreen = KmpScreen.REVIEW
                                }
                            }
                        )
                    }

                    KmpScreen.REVIEW -> {
                        ReviewScreen(
                            snapshot = displaySnapshot,
                            progressMap = progressMap,
                            settings = settings,
                            unseenRemainingCount = unseenRemainingCount,
                            canGoPrevious = reviewHistory.isNotEmpty(),
                            audioPlayer = audioPlayer,
                            onRate = { entry, rating ->
                                audioPlayer?.stop()
                                scope.launch {
                                    val undoSnap = repository.submitReviewWithUndo(entry.id, rating)
                                    reviewHistory = (reviewHistory.takeLast(49) + undoSnap)
                                    pinnedUndoCardId = null
                                    refreshAll()
                                }
                            },
                            onGoPrevious = {
                                val last = reviewHistory.lastOrNull() ?: return@ReviewScreen
                                audioPlayer?.stop()
                                scope.launch {
                                    repository.undoLastReview(last)
                                    reviewHistory = reviewHistory.dropLast(1)
                                    pinnedUndoCardId = last.entryId
                                    refreshAll()
                                }
                            },
                            onUnlockExtraNewCards = { count ->
                                scope.launch {
                                    pinnedUndoCardId = null
                                    extraNewAllowance += count
                                    refreshAll()
                                }
                            },
                            onReviewPendingEarly = {
                                scope.launch {
                                    includeLearnAhead = true
                                    queueSnapshot = repository.getQueueSnapshot(
                                        includeLearnAhead = true,
                                        extraNewAllowance = extraNewAllowance
                                    )
                                }
                            },
                            onFinish = {
                                audioPlayer?.stop()
                                includeLearnAhead = false
                                currentScreen = KmpScreen.HOME
                            }
                        )
                    }

                    KmpScreen.SENTENCES -> {
                        CommonSentencesScreen(
                            allSentences = allCommonSentences,
                            repository = repository,
                            searchQuery = sentenceQuery,
                            selectedCategory = selectedSentenceCategory,
                            bookmarkedIds = bookmarkedSentenceIds,
                            onlyBookmarked = onlyBookmarkedSentences,
                            audioPlayer = audioPlayer,
                            onSearchChange = { sentenceQuery = it },
                            onSelectCategory = { selectedSentenceCategory = it },
                            onToggleOnlyBookmarked = { onlyBookmarkedSentences = !onlyBookmarkedSentences },
                            onToggleBookmark = { id ->
                                bookmarkedSentenceIds = if (bookmarkedSentenceIds.contains(id)) {
                                    bookmarkedSentenceIds - id
                                } else {
                                    bookmarkedSentenceIds + id
                                }
                            }
                        )
                    }

                    KmpScreen.DICTIONARY -> {
                        DictionaryScreen(
                            entries = dictionary,
                            totalWords = stats.totalWords,
                            progressMap = progressMap,
                            searchQuery = searchQuery,
                            searchScope = searchScope,
                            fuzzySearch = fuzzySearch,
                            selectedEntry = selectedEntry,
                            audioPlayer = audioPlayer,
                            onSearchChange = { q ->
                                searchQuery = q
                                scope.launch { dictionary = repository.search(q, searchScope, fuzzySearch) }
                            },
                            onScopeChange = { nextScope ->
                                searchScope = nextScope
                                scope.launch { dictionary = repository.search(searchQuery, nextScope, fuzzySearch) }
                            },
                            onToggleFuzzy = { enabled ->
                                fuzzySearch = enabled
                                scope.launch { dictionary = repository.search(searchQuery, searchScope, enabled) }
                            },
                            onSelectEntry = {
                                audioPlayer?.stop()
                                selectedEntry = it
                            }
                        )
                    }

                    KmpScreen.STATS -> {
                        StatsScreen(
                            stats = stats,
                            weeklyTrend = weeklyTrend,
                            onOpenSettings = { currentScreen = KmpScreen.SETTINGS }
                        )
                    }

                    KmpScreen.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            isDaytime = isDaytime,
                            onUpdateSettings = { next ->
                                settings = next
                                scope.launch {
                                    repository.saveSettings(next)
                                    refreshAll()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShrineBackdropCanvas(
    modifier: Modifier = Modifier,
    domeTint: Color,
    archTint: Color
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Horizon base line
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, archTint.copy(alpha = 0.08f))
            ),
            topLeft = Offset(0f, h * 0.62f),
            size = Size(w, h * 0.38f)
        )

        // Left & right slim minarets
        val minaretWidth = w * 0.036f
        val leftMinaretX = w * 0.14f
        val rightMinaretX = w * 0.82f
        val minaretTopY = h * 0.24f
        val minaretBottomY = h * 0.88f

        listOf(leftMinaretX, rightMinaretX).forEach { mx ->
            drawRect(
                color = domeTint.copy(alpha = 0.14f),
                topLeft = Offset(mx, minaretTopY),
                size = Size(minaretWidth, minaretBottomY - minaretTopY)
            )
            // Minaret balcony
            drawRect(
                color = domeTint.copy(alpha = 0.19f),
                topLeft = Offset(mx - minaretWidth * 0.25f, h * 0.36f),
                size = Size(minaretWidth * 1.5f, h * 0.025f)
            )
            // Minaret finial
            val topPath = Path().apply {
                moveTo(mx, minaretTopY)
                lineTo(mx + minaretWidth * 0.5f, minaretTopY - h * 0.09f)
                lineTo(mx + minaretWidth, minaretTopY)
                close()
            }
            drawPath(topPath, color = domeTint.copy(alpha = 0.18f))
        }

        // Golden central dome of Imam Ali Shrine
        val domeCenterX = w * 0.5f
        val domeBaseY = h * 0.52f
        val domeRadiusX = w * 0.16f
        val domeHeight = h * 0.28f

        val domePath = Path().apply {
            moveTo(domeCenterX - domeRadiusX, domeBaseY)
            cubicTo(
                domeCenterX - domeRadiusX * 1.05f,
                domeBaseY - domeHeight * 0.68f,
                domeCenterX - domeRadiusX * 0.25f,
                domeBaseY - domeHeight,
                domeCenterX,
                domeBaseY - domeHeight * 1.06f
            )
            cubicTo(
                domeCenterX + domeRadiusX * 0.25f,
                domeBaseY - domeHeight,
                domeCenterX + domeRadiusX * 1.05f,
                domeBaseY - domeHeight * 0.68f,
                domeCenterX + domeRadiusX,
                domeBaseY
            )
            close()
        }
        drawPath(domePath, color = domeTint.copy(alpha = 0.16f))

        // Spire finial above dome
        drawLine(
            color = domeTint.copy(alpha = 0.22f),
            start = Offset(domeCenterX, domeBaseY - domeHeight * 1.06f),
            end = Offset(domeCenterX, domeBaseY - domeHeight * 1.24f),
            strokeWidth = 3f
        )

        // Central pointed Iwan arch & flanking colonnade arches
        val wallTopY = h * 0.52f
        drawRect(
            color = archTint.copy(alpha = 0.11f),
            topLeft = Offset(w * 0.08f, wallTopY),
            size = Size(w * 0.84f, h * 0.36f)
        )
        val iwanPath = Path().apply {
            moveTo(domeCenterX - w * 0.11f, h * 0.88f)
            lineTo(domeCenterX - w * 0.11f, h * 0.66f)
            quadraticTo(domeCenterX, h * 0.53f, domeCenterX + w * 0.11f, h * 0.66f)
            lineTo(domeCenterX + w * 0.11f, h * 0.88f)
            close()
        }
        drawPath(iwanPath, color = domeTint.copy(alpha = 0.13f))
    }
}

@Composable
private fun HomeScreen(
    stats: ReviewStatsSummary,
    sentencesCount: Int,
    onStartReview: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            ShrineBackdropCanvas(
                modifier = Modifier.matchParentSize(),
                domeTint = Color(0xFFD97706),
                archTint = NajafiColors.Accent
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = NajafiColors.Surface.copy(alpha = 0.90f)
                ),
                border = BorderStroke(1.dp, NajafiColors.Border)
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        "بارگاه علوی و گویش اصیل نجفی",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB45309)
                    )
                    Text("آماده مرور امروز (الگوریتم Anki SM-2)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "کارت‌های موعددار: ${stats.dueToday} · کارت‌های جدید امروز: ${stats.newRemainingToday}",
                        color = NajafiColors.MutedInk
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = NajafiColors.SubtleSurface
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("گنجینه واژگان", fontSize = 11.sp, color = NajafiColors.MutedInk)
                                Text(
                                    "${stats.totalWords} واژه · ${stats.reviewCards} مرور",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = NajafiColors.SubtleSurface
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("جملات پرکاربرد", fontSize = 11.sp, color = NajafiColors.MutedInk)
                                Text(
                                    "$sentencesCount جمله نجفی",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStartReview,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("شروع مرور", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewScreen(
    snapshot: ReviewQueueSnapshot,
    progressMap: Map<String, CardProgress>,
    settings: SchedulerSettings,
    unseenRemainingCount: Int,
    canGoPrevious: Boolean,
    audioPlayer: SentenceAudioPlayer?,
    onRate: (NajafiEntry, ReviewRating) -> Unit,
    onGoPrevious: () -> Unit,
    onUnlockExtraNewCards: (Int) -> Unit,
    onReviewPendingEarly: () -> Unit,
    onFinish: () -> Unit
) {
    val currentCard = snapshot.readyQueue.firstOrNull()
    val cardProgress = currentCard?.let { progressMap[it.id] }
    var showAnswer by remember(currentCard?.id, cardProgress?.reviewCount) { mutableStateOf(false) }
    var isAudioPlaying by remember(currentCard?.id) { mutableStateOf(false) }
    var audioError by remember(currentCard?.id) { mutableStateOf<String?>(null) }
    var customExtraCount by remember { mutableStateOf(10) }

    // Top action row above every flashcard & completion screen near صفحه اصلی
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onGoPrevious,
            enabled = canGoPrevious,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("لغت قبلی", fontSize = 12.sp)
        }

        TextButton(onClick = onFinish) {
            Text("صفحه اصلی", fontSize = 12.sp)
        }
    }

    if (currentCard == null) {
        val pendingCount = snapshot.pendingLearningQueue.size
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pendingCount > 0) {
                    Text("کارت‌های یادگیری در صف انتظارند", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(
                        "$pendingCount کارت تا حدود ${snapshot.nextPendingWaitMinutes ?: 1} دقیقه دیگر آماده مرور می‌شوند.",
                        color = NajafiColors.MutedInk,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = onReviewPendingEarly) { Text("مرور زودهنگام") }
                } else {
                    Text("مرور امروز به پایان رسید!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text("تمامی کارت‌های موعددار و جدید امروز را مرور کردید.", color = NajafiColors.MutedInk, textAlign = TextAlign.Center)
                }

                if (unseenRemainingCount > 0) {
                    HorizontalDivider(color = NajafiColors.Border)
                    Text(
                        "افزودن لغات جدید اضافی برای امروز",
                        style = MaterialTheme.typography.titleMedium,
                        color = NajafiColors.Accent
                    )
                    Text(
                        "$unseenRemainingCount لغت دیده‌نشده باقی مانده است.",
                        fontSize = 12.sp,
                        color = NajafiColors.MutedInk
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 20).forEach { preset ->
                            val clamped = minOf(preset, unseenRemainingCount)
                            if (clamped > 0) {
                                OutlinedButton(
                                    onClick = { onUnlockExtraNewCards(clamped) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("+$clamped لغت", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = { customExtraCount = (customExtraCount - 1).coerceAtLeast(1) }) {
                            Icon(Icons.Default.Remove, contentDescription = "کم کردن")
                        }
                        Text(
                            "${customExtraCount.coerceAtMost(unseenRemainingCount)} لغت",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = { customExtraCount = (customExtraCount + 1).coerceAtMost(unseenRemainingCount) }) {
                            Icon(Icons.Default.Add, contentDescription = "اضافه کردن")
                        }
                        Button(
                            onClick = {
                                val target = customExtraCount.coerceIn(1, unseenRemainingCount)
                                onUnlockExtraNewCards(target)
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("افزودن به مرور", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedButton(onClick = onFinish) { Text("بازگشت به صفحه اصلی") }
            }
        }
        return
    }

    val cardState = cardProgress?.state ?: CardState.NEW
    val currentEase = cardProgress?.easePercent ?: AnkiScheduler.DEFAULT_EASE_PERCENT
    val currentInterval = cardProgress?.intervalDays ?: 0
    val reviewCount = cardProgress?.reviewCount ?: 0
    val previews = remember(cardProgress, settings) {
        AnkiScheduler.previewAllRatings(cardProgress, settings)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${cardState.labelFa} · مرور: $reviewCount · بازه: $currentInterval روز · EF: $currentEase٪",
                fontSize = 12.sp,
                color = NajafiColors.MutedInk
            )
            Text(
                "باقی‌مانده: ${snapshot.readyQueue.size}",
                fontSize = 12.sp,
                color = NajafiColors.MutedInk
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    currentCard.arabicVocalized,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(currentCard.finglishWord, color = NajafiColors.MutedInk, fontSize = 16.sp)

                if (showAnswer) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = NajafiColors.Border)
                    Text(
                        currentCard.persianTranslation,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NajafiColors.Accent,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(currentCard.exampleVocalized, fontSize = 20.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(currentCard.exampleFinglish, fontSize = 13.sp, color = NajafiColors.MutedInk, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(currentCard.examplePersian, fontSize = 15.sp, textAlign = TextAlign.Center)
                    if (audioPlayer != null) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                if (isAudioPlaying) {
                                    audioPlayer.stop()
                                    isAudioPlaying = false
                                } else {
                                    audioError = null
                                    audioPlayer.playSentence(currentCard.id, currentCard.exampleVocalized) { playing, err ->
                                        isAudioPlaying = playing
                                        audioError = err
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                if (isAudioPlaying) Icons.Default.Stop else Icons.Default.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isAudioPlaying) "توقف پخش" else "پخش صوتی جمله")
                        }
                        if (audioError != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(audioError!!, fontSize = 11.sp, color = NajafiColors.Again, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!showAnswer) {
            Button(
                onClick = {
                    showAnswer = true
                    if (audioPlayer != null) {
                        audioError = null
                        audioPlayer.playSentence(currentCard.id, currentCard.exampleVocalized) { playing, err ->
                            isAudioPlaying = playing
                            audioError = err
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("نمایش پاسخ", fontSize = 16.sp)
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewRating.entries.forEach { rating ->
                    val btnColor = when (rating) {
                        ReviewRating.AGAIN -> NajafiColors.Again
                        ReviewRating.HARD -> NajafiColors.Hard
                        ReviewRating.GOOD -> NajafiColors.Good
                        ReviewRating.EASY -> NajafiColors.Easy
                    }
                    val previewText = previews[rating]?.displayFa ?: ""
                    Button(
                        onClick = { onRate(currentCard, rating) },
                        modifier = Modifier.weight(1f).height(64.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = btnColor)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rating.labelFa, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(previewText, fontSize = 10.sp, color = Color.White.copy(alpha = 0.92f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommonSentencesScreen(
    allSentences: List<CommonSentenceEntry>,
    repository: DictionaryRepository,
    searchQuery: String,
    selectedCategory: String?,
    bookmarkedIds: Set<String>,
    onlyBookmarked: Boolean,
    audioPlayer: SentenceAudioPlayer?,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onToggleOnlyBookmarked: () -> Unit,
    onToggleBookmark: (String) -> Unit
) {
    var activeAudioId by remember { mutableStateOf<String?>(null) }
    val categories = remember(allSentences) {
        allSentences.map { it.category }.distinct()
    }
    val filtered = remember(allSentences, searchQuery, selectedCategory, bookmarkedIds, onlyBookmarked) {
        val base = if (onlyBookmarked) {
            allSentences.filter { bookmarkedIds.contains(it.id) }
        } else {
            allSentences
        }
        repository.searchCommonSentences(base, searchQuery, selectedCategory)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("جملات پرکاربرد نجفی", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${allSentences.size} جمله کاربردی در گویش نجفی",
                    fontSize = 12.sp,
                    color = NajafiColors.MutedInk
                )
            }
            OutlinedButton(
                onClick = onToggleOnlyBookmarked,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    if (onlyBookmarked) 2.dp else 1.dp,
                    if (onlyBookmarked) NajafiColors.Accent else NajafiColors.Border
                )
            ) {
                Icon(
                    if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = NajafiColors.Accent
                )
                Spacer(Modifier.width(4.dp))
                Text("نشان‌شده (${bookmarkedIds.size})", fontSize = 11.sp)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("جستجو در جملات نجفی (عربی، فارسی یا فینگلیش)...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "پاک کردن")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = { Text("همه (${allSentences.size})", fontSize = 11.sp) }
            )
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        Text(
            "نمایش ${filtered.size} جمله",
            fontSize = 12.sp,
            color = NajafiColors.MutedInk
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered, key = { it.id }) { item ->
                val isBookmarked = bookmarkedIds.contains(item.id)
                val isPlaying = activeAudioId == item.id
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
                    border = BorderStroke(1.dp, NajafiColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.category, fontSize = 11.sp, color = NajafiColors.Accent, fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onToggleBookmark(item.id) }) {
                                    Icon(
                                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "نشان کردن",
                                        tint = if (isBookmarked) NajafiColors.Accent else NajafiColors.MutedInk
                                    )
                                }
                                if (audioPlayer != null) {
                                    OutlinedButton(
                                        onClick = {
                                            if (isPlaying) {
                                                audioPlayer.stop()
                                                activeAudioId = null
                                            } else {
                                                activeAudioId = item.id
                                                audioPlayer.playSentence(item.id, item.arabicVocalized) { playing, _ ->
                                                    if (!playing && activeAudioId == item.id) {
                                                        activeAudioId = null
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Default.Stop else Icons.Default.VolumeUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isPlaying) "توقف" else "پخش", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        Text(item.arabicVocalized, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(item.finglish, fontSize = 12.sp, color = NajafiColors.MutedInk)
                        Text(item.persian, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = NajafiColors.Accent)
                        if (!item.note.isNullOrBlank()) {
                            Text("نکته: ${item.note}", fontSize = 11.sp, color = NajafiColors.MutedInk)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionaryScreen(
    entries: List<NajafiEntry>,
    totalWords: Int,
    progressMap: Map<String, CardProgress>,
    searchQuery: String,
    searchScope: SearchFieldScope,
    fuzzySearch: Boolean,
    selectedEntry: NajafiEntry?,
    audioPlayer: SentenceAudioPlayer?,
    onSearchChange: (String) -> Unit,
    onScopeChange: (SearchFieldScope) -> Unit,
    onToggleFuzzy: (Boolean) -> Unit,
    onSelectEntry: (NajafiEntry?) -> Unit
) {
    if (selectedEntry != null) {
        val p = progressMap[selectedEntry.id]
        var isAudioPlaying by remember(selectedEntry.id) { mutableStateOf(false) }
        var audioError by remember(selectedEntry.id) { mutableStateOf<String?>(null) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { onSelectEntry(null) }) { Text("بازگشت به فهرست") }
                Text(selectedEntry.arabicVocalized, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(selectedEntry.finglishWord, color = NajafiColors.MutedInk)
                Text(selectedEntry.persianTranslation, fontSize = 20.sp, color = NajafiColors.Accent)
                HorizontalDivider(color = NajafiColors.Border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مثال کاربردی:", fontWeight = FontWeight.SemiBold)
                    if (audioPlayer != null) {
                        OutlinedButton(
                            onClick = {
                                if (isAudioPlaying) {
                                    audioPlayer.stop()
                                    isAudioPlaying = false
                                } else {
                                    audioError = null
                                    audioPlayer.playSentence(selectedEntry.id, selectedEntry.exampleVocalized) { playing, err ->
                                        isAudioPlaying = playing
                                        audioError = err
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                if (isAudioPlaying) Icons.Default.Stop else Icons.Default.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isAudioPlaying) "توقف پخش" else "پخش صوتی جمله", fontSize = 12.sp)
                        }
                    }
                }
                if (audioError != null) {
                    Text(audioError!!, fontSize = 11.sp, color = NajafiColors.Again)
                }
                Text(selectedEntry.exampleVocalized, fontSize = 18.sp)
                Text(selectedEntry.exampleFinglish, color = NajafiColors.MutedInk, fontSize = 13.sp)
                Text(selectedEntry.examplePersian)
                HorizontalDivider(color = NajafiColors.Border)
                if (p != null) {
                    Text(
                        "وضعیت: ${p.state.labelFa} · تعداد مرور: ${p.reviewCount} · بازه فعلی: ${p.intervalDays} روز · ضریب آسانی: ${p.easePercent}٪",
                        fontSize = 12.sp,
                        color = NajafiColors.MutedInk
                    )
                } else {
                    Text(
                        "وضعیت: کارت جدید · ضریب آسانی پیش‌فرض: ۲۵۰٪",
                        fontSize = 12.sp,
                        color = NajafiColors.MutedInk
                    )
                }
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("جستجوی پیشرفته (عربی، ترجمه فارسی یا فینگلیش)...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "پاک کردن جستجو")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchFieldScope.entries.forEach { scopeOption ->
                val selected = searchScope == scopeOption
                OutlinedButton(
                    onClick = { onScopeChange(scopeOption) },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) NajafiColors.Accent else NajafiColors.Border
                    )
                ) {
                    Text(
                        scopeOption.labelFa,
                        fontSize = 11.sp,
                        maxLines = 1,
                        color = if (selected) NajafiColors.Accent else NajafiColors.MutedInk
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "نمایش ${entries.size} واژه از کل ${if (totalWords > 0) totalWords else entries.size} مدخل",
                fontSize = 12.sp,
                color = NajafiColors.MutedInk
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("جستجوی فازی", fontSize = 12.sp, color = NajafiColors.MutedInk)
                Spacer(Modifier.width(6.dp))
                Switch(checked = fuzzySearch, onCheckedChange = onToggleFuzzy)
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { item ->
                Card(
                    onClick = { onSelectEntry(item) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
                    border = BorderStroke(1.dp, NajafiColors.Border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(item.arabicVocalized, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("${item.finglishWord} · ${item.persianTranslation}", color = NajafiColors.MutedInk, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyReviewTrendChart(points: List<DailyReviewTrendPoint>) {
    if (points.isEmpty()) return
    val maxY = max(5, points.maxOf { max(it.reviewsCount, it.newIntroducedCount) })
    val primaryColor = NajafiColors.Accent
    val secondaryColor = NajafiColors.Easy
    val gridColor = NajafiColors.Border

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("روند مرور لغات در هفته گذشته", style = MaterialTheme.typography.titleMedium)
            Text("حداکثر: $maxY", fontSize = 11.sp, color = NajafiColors.MutedInk)
        }

        Canvas(
            modifier = Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val count = points.size
            if (count < 2) return@Canvas
            val w = size.width
            val h = size.height
            val stepX = w / (count - 1).toFloat()

            // Horizontal grid lines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f
                )
            }

            fun yFor(value: Int): Float = h - (value.toFloat() / maxY.toFloat()) * (h - 14f) - 6f

            // Reviews line & fill
            val reviewPath = Path()
            val fillPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = yFor(pt.reviewsCount)
                if (idx == 0) {
                    reviewPath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    reviewPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (idx == count - 1) {
                    fillPath.lineTo(x, h)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.24f), Color.Transparent)
                )
            )
            drawPath(
                path = reviewPath,
                color = primaryColor,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )

            // New words line
            val newPath = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = yFor(pt.newIntroducedCount)
                if (idx == 0) newPath.moveTo(x, y) else newPath.lineTo(x, y)
            }
            drawPath(
                path = newPath,
                color = secondaryColor,
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )

            // Dots
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                drawCircle(color = primaryColor, radius = 6f, center = Offset(x, yFor(pt.reviewsCount)))
                drawCircle(color = secondaryColor, radius = 4.5f, center = Offset(x, yFor(pt.newIntroducedCount)))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(pt.labelFa, fontSize = 10.sp, color = NajafiColors.MutedInk)
                    Text("${pt.reviewsCount}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NajafiColors.Accent)
                }
            }
        }
    }
}

@Composable
private fun StatsScreen(
    stats: ReviewStatsSummary,
    weeklyTrend: List<DailyReviewTrendPoint>,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                WeeklyReviewTrendChart(points = weeklyTrend)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("آمار الگوریتم Anki SM-2", style = MaterialTheme.typography.headlineMedium)
                Text("کل واژگان فرهنگ: ${stats.totalWords}")
                Text("کارت‌های جدید (New): ${stats.newCards}")
                Text("کارت‌های در حال یادگیری (Learning): ${stats.learningCards}")
                Text("کارت‌های مرور دوره‌ای (Review): ${stats.reviewCards}")
                Text("کارت‌های بازآموزی (Relearning): ${stats.relearningCards}")
                HorizontalDivider(color = NajafiColors.Border)
                Text("مجموع مرورهای ثبت‌شده: ${stats.totalReviews}")
                Text("مرورهای امروز: ${stats.reviewedToday}")
                Text("نرخ یادآوری: ${stats.retentionRatePercent}٪ · میانگین ضریب آسانی: ${stats.avgEasePercent}٪")
                Text("کارت‌های موعددار امروز: ${stats.dueToday} · جدید باقی‌مانده: ${stats.newRemainingToday}")
            }
        }

        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Settings, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("رفتن به تنظیمات، تم‌ها و رنگ اصلی")
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: SchedulerSettings,
    isDaytime: Boolean,
    onUpdateSettings: (SchedulerSettings) -> Unit
) {
    val accentChoices = listOf(
        "فیروزه‌ای" to "#0D9488",
        "آبی آسمانی" to "#0284C7",
        "زمردی" to "#059669",
        "طلایی" to "#D97706",
        "مرجانی" to "#E11D48",
        "بنفش" to "#7C3AED"
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NajafiColors.Surface),
            border = BorderStroke(1.dp, NajafiColors.Border)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("انتخاب رنگ اصلی سفارشی", style = MaterialTheme.typography.titleMedium)
                accentChoices.chunked(3).forEach { rowChoices ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowChoices.forEach { (label, hex) ->
                            val selected = settings.accentOverrideHex == hex
                            OutlinedButton(
                                onClick = { onUpdateSettings(settings.copy(accentOverrideHex = hex)) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) NajafiColors.Accent else NajafiColors.Border
                                )
                            ) {
                                Text(label, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (settings.accentOverrideHex != null) {
                    TextButton(onClick = { onUpdateSettings(settings.copy(accentOverrideHex = null)) }) {
                        Text("بازگردانی رنگ پیش‌فرض تم")
                    }
                }

                HorizontalDivider(color = NajafiColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = NajafiColors.Accent)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("تغییر خودکار تم بر اساس ساعت روز", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "روز (۰۶:۰۰ تا ۱۸:۰۰): ${settings.autoDayTheme.labelFa} · شب: ${settings.autoNightTheme.labelFa}",
                                fontSize = 11.sp,
                                color = NajafiColors.MutedInk
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoThemeByTime,
                        onCheckedChange = { enabled ->
                            onUpdateSettings(settings.copy(autoThemeByTime = enabled))
                        }
                    )
                }

                if (settings.autoThemeByTime) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NajafiColors.SubtleSurface
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (isDaytime) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                contentDescription = null,
                                tint = NajafiColors.Accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isDaytime) "اکنون بازه روز فعال است (۰۶:۰۰ تا ۱۸:۰۰)" else "اکنون بازه شب فعال است (۱۸:۰۰ تا ۰۶:۰۰)",
                                fontSize = 12.sp,
                                color = NajafiColors.Accent
                            )
                        }
                    }
                }

                HorizontalDivider(color = NajafiColors.Border)

                Text("تم رنگی اپلیکیشن", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.filter { !it.isCustom }.forEach { mode ->
                        val selected = settings.themeMode == mode
                        OutlinedButton(
                            onClick = {
                                val nextAutoDay = if (!mode.isDark) mode else settings.autoDayTheme
                                val nextAutoNight = if (mode.isDark) mode else settings.autoNightTheme
                                onUpdateSettings(
                                    settings.copy(
                                        themeMode = mode,
                                        accentOverrideHex = null,
                                        autoDayTheme = nextAutoDay,
                                        autoNightTheme = nextAutoNight
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) NajafiColors.Accent else NajafiColors.Border
                            )
                        ) {
                            Text(mode.labelFa, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                Text("تم‌های رنگی سفارشی و شاد", style = MaterialTheme.typography.titleMedium)
                val customModes = AppThemeMode.entries.filter { it.isCustom }
                customModes.chunked(2).forEach { rowModes ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowModes.forEach { mode ->
                            val selected = settings.themeMode == mode
                            OutlinedButton(
                                onClick = {
                                    val nextAutoDay = if (!mode.isDark) mode else settings.autoDayTheme
                                    val nextAutoNight = if (mode.isDark) mode else settings.autoNightTheme
                                    onUpdateSettings(
                                        settings.copy(
                                            themeMode = mode,
                                            accentOverrideHex = null,
                                            autoDayTheme = nextAutoDay,
                                            autoNightTheme = nextAutoNight
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) NajafiColors.Accent else NajafiColors.Border
                                )
                            ) {
                                Text(mode.labelFa, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }

                HorizontalDivider(color = NajafiColors.Border)

                Text("تنظیمات ضرایب SM-2", style = MaterialTheme.typography.titleMedium)
                Text("سهمیه کارت جدید روزانه: ${settings.newCardsPerDay}")
                Slider(
                    value = settings.newCardsPerDay.toFloat(),
                    onValueChange = {
                        onUpdateSettings(settings.copy(newCardsPerDay = it.roundToInt().coerceIn(1, 50)))
                    },
                    valueRange = 1f..50f
                )

                Text("ضریب اصلاح بازه (m): ${(settings.intervalModifier * 100).roundToInt() / 100.0}")
                Slider(
                    value = settings.intervalModifier.toFloat(),
                    onValueChange = {
                        val rounded = (it * 20).roundToInt() / 20.0
                        onUpdateSettings(settings.copy(intervalModifier = rounded))
                    },
                    valueRange = 0.5f..2.0f
                )

                Text("بازه دکمه سخت: ${settings.hardIntervalDays} روز")
                Slider(
                    value = settings.hardIntervalDays.toFloat(),
                    onValueChange = {
                        onUpdateSettings(settings.copy(hardIntervalDays = it.roundToInt().coerceIn(1, 15)))
                    },
                    valueRange = 1f..15f
                )

                Text("بازه دکمه آسان: ${settings.easyIntervalDays} روز")
                Slider(
                    value = settings.easyIntervalDays.toFloat(),
                    onValueChange = {
                        onUpdateSettings(settings.copy(easyIntervalDays = it.roundToInt().coerceIn(2, 30)))
                    },
                    valueRange = 2f..30f
                )

                OutlinedButton(
                    onClick = {
                        onUpdateSettings(
                            SchedulerSettings(
                                themeMode = settings.themeMode,
                                accentOverrideHex = settings.accentOverrideHex,
                                autoThemeByTime = settings.autoThemeByTime,
                                autoDayTheme = settings.autoDayTheme,
                                autoNightTheme = settings.autoNightTheme
                            )
                        )
                    }
                ) {
                    Text("بازگردانی پیش‌فرض Anki")
                }
            }
        }
    }
}
