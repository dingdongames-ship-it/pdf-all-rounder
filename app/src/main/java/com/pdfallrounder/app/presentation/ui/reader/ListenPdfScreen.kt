package com.pdfallrounder.app.presentation.ui.reader

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.presentation.TTSEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Modern Listen PDF / Audio Document Reader:
 * Features sentence-level word tracking, continuous auto-advance across pages,
 * pre-cached text loading, speed controls, voice selector, and sleep timer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenPdfScreen(
    documentPath: String,
    pageTextProvider: (suspend (Int) -> String?)? = null,
    totalPages: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var currentPage by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var currentPageText by remember { mutableStateOf("") }
    var isSpeaking by remember { mutableStateOf(false) }
    var voiceName by remember { mutableStateOf("") }
    var availableVoices by remember { mutableStateOf<List<String>>(emptyList()) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var showSleepTimerPicker by remember { mutableStateOf(false) }

    // Word / Sentence tracking
    var wordRange by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // Sleep timer state
    var sleepTimerRemainingSeconds by remember { mutableIntStateOf(0) }

    // Page text cache to avoid repeated synchronous disk reads
    val textCache = remember { mutableStateMapOf<Int, String>() }

    val ttsEngine = remember {
        TTSEngine(context).apply {
            onUtteranceStarted = {
                isSpeaking = true
            }
            onUtteranceCompleted = {
                isSpeaking = false
                wordRange = null
                // Continuous reading: auto-advance to next page if still playing
                if (isPlaying) {
                    if (currentPage < totalPages - 1) {
                        currentPage++
                    } else {
                        isPlaying = false
                    }
                }
            }
            onRangeStart = { start, end ->
                wordRange = start to end
            }
        }
    }

    LaunchedEffect(ttsEngine) {
        availableVoices = ttsEngine.getAvailableVoiceNames()
        voiceName = ttsEngine.getCurrentVoiceName()
    }

    // Sleep Timer countdown
    LaunchedEffect(sleepTimerRemainingSeconds, isPlaying) {
        if (sleepTimerRemainingSeconds > 0 && isPlaying) {
            delay(1000L)
            sleepTimerRemainingSeconds--
            if (sleepTimerRemainingSeconds == 0) {
                ttsEngine.stop()
                isPlaying = false
            }
        }
    }

    // Asynchronously load current and neighbor pages into memory
    LaunchedEffect(currentPage, documentPath) {
        withContext(Dispatchers.IO) {
            val pagesToLoad = listOf(currentPage, currentPage + 1, currentPage - 1)
                .filter { it in 0 until totalPages && !textCache.containsKey(it) }

            for (p in pagesToLoad) {
                val text = if (pageTextProvider != null) {
                    pageTextProvider(p) ?: ""
                } else {
                    try {
                        val doc = com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeOpenDocument(documentPath)
                        val tp = com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeLoadTextPage(doc, p)
                        val extracted = com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeGetPageText(tp)
                        com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeCloseTextPage(tp)
                        com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeCloseDocument(doc)
                        extracted
                    } catch (_: Exception) {
                        ""
                    }
                }
                textCache[p] = text
            }
        }
        currentPageText = textCache[currentPage] ?: ""

        // If continuous playback is active, speak the new page
        if (isPlaying && currentPageText.isNotBlank()) {
            ttsEngine.speak(currentPageText, speed)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ttsEngine.stop()
            ttsEngine.shutdown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.listen_pdf), style = MaterialTheme.typography.titleMedium)
                        if (sleepTimerRemainingSeconds > 0) {
                            val mins = sleepTimerRemainingSeconds / 60
                            val secs = sleepTimerRemainingSeconds % 60
                            Text(
                                String.format("%02d:%02d remaining", mins, secs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        ttsEngine.stop()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    // Sleep Timer
                    IconButton(onClick = { showSleepTimerPicker = true }) {
                        Icon(
                            Icons.Default.Bedtime,
                            contentDescription = stringResource(R.string.sleep_timer),
                            tint = if (sleepTimerRemainingSeconds > 0) MaterialTheme.colorScheme.primary
                            else LocalContentColor.current
                        )
                    }
                    // Voice picker
                    IconButton(onClick = { showVoicePicker = true }) {
                        Icon(Icons.Default.RecordVoiceOver, stringResource(R.string.voice))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Page indicator pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = stringResource(R.string.page_number_of, currentPage + 1, totalPages),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(16.dp))

            // Animated listening indicator / wave visualization
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (isSpeaking)
                                listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), Color.Transparent)
                            else
                                listOf(MaterialTheme.colorScheme.surfaceVariant, Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isSpeaking) Icons.Default.Hearing else Icons.Default.Headphones,
                    contentDescription = null,
                    modifier = Modifier.size(60.dp),
                    tint = if (isSpeaking) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))

            // Current text display with real-time word tracking highlight
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                tonalElevation = 1.dp
            ) {
                val scrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(scrollState)
                ) {
                    if (currentPageText.isBlank()) {
                        Text(
                            text = stringResource(R.string.empty_page),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        val annotatedText = remember(currentPageText, wordRange) {
                            buildAnnotatedString {
                                val range = wordRange
                                if (range != null && range.first >= 0 && range.second <= currentPageText.length && range.first < range.second) {
                                    append(currentPageText.substring(0, range.first))
                                    withStyle(
                                        SpanStyle(
                                            background = Color(0xFFFFD54F),
                                            color = Color.Black,
                                            fontWeight = FontWeight.Bold
                                        )
                                    ) {
                                        append(currentPageText.substring(range.first, range.second))
                                    }
                                    append(currentPageText.substring(range.second))
                                } else {
                                    append(currentPageText)
                                }
                            }
                        }
                        Text(
                            text = annotatedText,
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 24.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Speed control slider
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Speed, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    String.format("%.1fx", speed),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(36.dp)
                )
                Slider(
                    value = speed,
                    onValueChange = {
                        speed = it
                        ttsEngine.setSpeed(it)
                    },
                    valueRange = 0.5f..2.5f,
                    steps = 7,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            // Playback controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Previous page
                FilledTonalIconButton(
                    onClick = {
                        ttsEngine.stop()
                        if (currentPage > 0) currentPage--
                    },
                    enabled = currentPage > 0
                ) {
                    Icon(Icons.Default.SkipPrevious, stringResource(R.string.previous_page))
                }

                // Play / Pause
                FilledIconButton(
                    onClick = {
                        if (isPlaying) {
                            ttsEngine.stop()
                            isPlaying = false
                        } else {
                            if (currentPageText.isNotEmpty()) {
                                isPlaying = true
                                ttsEngine.speak(currentPageText, speed)
                            }
                        }
                    },
                    modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) stringResource(R.string.pause) else stringResource(R.string.play),
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Next page
                FilledTonalIconButton(
                    onClick = {
                        ttsEngine.stop()
                        if (currentPage < totalPages - 1) currentPage++
                    },
                    enabled = currentPage < totalPages - 1
                ) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.next_page))
                }
            }
        }
    }

    // Voice picker bottom sheet
    if (showVoicePicker) {
        ModalBottomSheet(
            onDismissRequest = { showVoicePicker = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    stringResource(R.string.select_voice),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))

                availableVoices.forEach { name ->
                    ListItem(
                        headlineContent = { Text(name) },
                        leadingContent = {
                            Icon(
                                Icons.Default.RecordVoiceOver,
                                null,
                                tint = if (name == voiceName) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingContent = {
                            if (name == voiceName) {
                                Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (name == voiceName) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                else Color.Transparent
                            )
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Sleep Timer Picker Dialog
    if (showSleepTimerPicker) {
        AlertDialog(
            onDismissRequest = { showSleepTimerPicker = false },
            title = { Text(stringResource(R.string.sleep_timer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val options = listOf(
                        0 to stringResource(R.string.sleep_timer_off),
                        15 to stringResource(R.string.timer_15m),
                        30 to stringResource(R.string.timer_30m),
                        45 to stringResource(R.string.timer_45m),
                        60 to stringResource(R.string.timer_60m)
                    )
                    options.forEach { (mins, label) ->
                        OutlinedButton(
                            onClick = {
                                sleepTimerRemainingSeconds = mins * 60
                                showSleepTimerPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerPicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
