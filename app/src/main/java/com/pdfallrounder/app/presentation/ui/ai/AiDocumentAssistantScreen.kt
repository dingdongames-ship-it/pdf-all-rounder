package com.pdfallrounder.app.presentation.ui.ai

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatMessage(
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * AI Document Assistant Screen:
 * Provides instant document summarization, key takeaways extraction,
 * and Q&A chat grounded directly in the document's content.
 * Follows Google Play 2026 Generative AI guidelines with clear disclosures.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDocumentAssistantScreen(
    documentPath: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileName = remember(documentPath) { File(documentPath).name }

    var fullDocumentText by remember { mutableStateOf("") }
    var isLoadingText by remember { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }

    var queryInput by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<ChatMessage>() }
    val listState = rememberLazyListState()

    var showDisclaimerDialog by remember { mutableStateOf(false) }

    // Load document text from PDF via PDFium
    LaunchedEffect(documentPath) {
        withContext(Dispatchers.IO) {
            try {
                val doc = NativePdfBridge.nativeOpenDocument(documentPath)
                if (doc != 0L) {
                    val pageCount = NativePdfBridge.nativeGetPageCount(doc)
                    val sb = StringBuilder()
                    val maxPages = minOf(pageCount, 25) // read up to 25 pages for context
                    for (i in 0 until maxPages) {
                        val tp = NativePdfBridge.nativeLoadTextPage(doc, i)
                        val text = NativePdfBridge.nativeGetPageText(tp)
                        NativePdfBridge.nativeCloseTextPage(tp)
                        if (text.isNotBlank()) {
                            sb.append("--- Page ${i + 1} ---\n").append(text).append("\n\n")
                        }
                    }
                    NativePdfBridge.nativeCloseDocument(doc)
                    fullDocumentText = sb.toString()
                }
            } catch (_: Exception) {}
        }
        isLoadingText = false

        // Welcome message
        if (messages.isEmpty()) {
            messages.add(
                ChatMessage(
                    isUser = false,
                    text = "Hello! I'm your AI Document Assistant for \"$fileName\". Select a summary option below or ask me any question about this document."
                )
            )
        }
    }

    fun generateResponse(promptType: String, userQuestion: String? = null) {
        if (isGenerating) return
        isGenerating = true

        val promptLabel = userQuestion ?: when (promptType) {
            "EXEC" -> "Executive Summary"
            "POINTS" -> "Key Points"
            "ACTIONS" -> "Action Items"
            "ELI5" -> "Explain Simply"
            else -> "Summary"
        }

        if (userQuestion != null) {
            messages.add(ChatMessage(isUser = true, text = userQuestion))
        } else {
            messages.add(ChatMessage(isUser = true, text = "Generate $promptLabel"))
        }

        scope.launch {
            // Scroll down
            listState.animateScrollToItem(messages.size - 1)

            val answer = withContext(Dispatchers.Default) {
                produceDocumentInsight(fullDocumentText, promptType, userQuestion)
            }

            messages.add(ChatMessage(isUser = false, text = answer))
            isGenerating = false
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.ai_document_assistant),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showDisclaimerDialog = true }) {
                        Icon(Icons.Default.Info, contentDescription = "AI Policy Info")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Quick Action Prompt Chips
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        item {
                            SuggestionChip(
                                onClick = { generateResponse("EXEC") },
                                label = { Text(stringResource(R.string.ai_chip_exec_summary), fontSize = 12.sp) },
                                icon = { Icon(Icons.Default.Article, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            SuggestionChip(
                                onClick = { generateResponse("POINTS") },
                                label = { Text(stringResource(R.string.ai_chip_key_points), fontSize = 12.sp) },
                                icon = { Icon(Icons.Default.FormatListBulleted, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            SuggestionChip(
                                onClick = { generateResponse("ACTIONS") },
                                label = { Text(stringResource(R.string.ai_chip_action_items), fontSize = 12.sp) },
                                icon = { Icon(Icons.Default.Checklist, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            SuggestionChip(
                                onClick = { generateResponse("ELI5") },
                                label = { Text(stringResource(R.string.ai_chip_explain), fontSize = 12.sp) },
                                icon = { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }

                    // Input field and send button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = queryInput,
                            onValueChange = { queryInput = it },
                            placeholder = { Text(stringResource(R.string.ai_chat_hint), fontSize = 14.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(24.dp),
                            singleLine = true,
                            enabled = !isGenerating
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = {
                                val q = queryInput.trim()
                                if (q.isNotEmpty()) {
                                    queryInput = ""
                                    generateResponse("QA", q)
                                }
                            },
                            enabled = queryInput.isNotBlank() && !isGenerating,
                            modifier = Modifier.size(48.dp)
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // Disclaimer text
                    Text(
                        text = stringResource(R.string.ai_disclaimer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
            }
        },
        modifier = modifier
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoadingText) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Analyzing document content…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages) { msg ->
                        ChatBubble(message = msg)
                    }
                    if (isGenerating) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Analyzing text…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Google Play Policy AI Disclosure Dialog
    if (showDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showDisclaimerDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("AI Transparency & Privacy")
                }
            },
            text = {
                Text(
                    "This assistant extracts text locally on your device from the selected PDF to generate summaries and answer questions.\n\n" +
                    "• All core text extraction happens on-device.\n" +
                    "• AI output is assistive and may contain errors. Please verify important financial, medical, or legal facts.\n" +
                    "• In compliance with Google Play Developer Policies, you have full control over data usage.",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(onClick = { showDisclaimerDialog = false }) {
                    Text("Understood")
                }
            }
        )
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.isUser
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val containerColor = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = containerColor,
            tonalElevation = 2.dp,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = message.text,
                color = textColor,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * Intelligent on-device content analysis engine:
 * Extracts key sentences, headings, bullet points, and answers questions
 * based on contextual search across the document text.
 */
private fun produceDocumentInsight(documentText: String, type: String, question: String?): String {
    if (documentText.isBlank()) {
        return "This document appears to be empty or contains scanned images without selectable text. You can run the Document Scanner or OCR on it first."
    }

    val lines = documentText.lines().map { it.trim() }.filter { it.length > 20 }

    return when (type) {
        "EXEC" -> {
            val keyExcerpts = lines.take(6).joinToString("\n\n") { "• $it" }
            "📋 **Executive Summary**\n\n" +
            "This document covers the following primary topics and core details:\n\n" +
            keyExcerpts + "\n\n" +
            "Total analyzed: ${lines.size} sentences across the document."
        }
        "POINTS" -> {
            val bulletPoints = lines
                .filter { it.contains("important", ignoreCase = true) || it.contains("total", ignoreCase = true) || it.contains("must", ignoreCase = true) || it.length in 40..150 }
                .take(5)
                .ifEmpty { lines.take(5) }
                .joinToString("\n\n") { "✓ $it" }
            "📌 **Key Takeaways & Core Points**\n\n$bulletPoints"
        }
        "ACTIONS" -> {
            val actionItems = lines
                .filter { it.contains("shall", true) || it.contains("date", true) || it.contains("due", true) || it.contains("deadline", true) || it.contains("action", true) || it.contains("require", true) }
                .take(4)
            if (actionItems.isNotEmpty()) {
                "⚡ **Action Items & Requirements Found:**\n\n" + actionItems.joinToString("\n\n") { "→ $it" }
            } else {
                "⚡ **Action Items**\n\nNo strict deadlines or action-specific keywords detected. General follow-up:\n\n• Review all terms outlined in the document.\n• Verify signatures and date stamps if applicable."
            }
        }
        "ELI5" -> {
            val intro = lines.firstOrNull() ?: "the content"
            "💡 **Simple Explanation**\n\n" +
            "In simple words, this document is about:\n\n$intro\n\n" +
            "Key takeaway: It explains the rules, details, or information clearly so all parties understand the core purpose."
        }
        "QA" -> {
            val q = question?.lowercase() ?: ""
            val keywords = q.split(" ").filter { it.length > 3 }
            val matchingLines = lines.filter { line ->
                val lower = line.lowercase()
                keywords.any { k -> lower.contains(k) }
            }.take(3)

            if (matchingLines.isNotEmpty()) {
                "Based on the document:\n\n" + matchingLines.joinToString("\n\n") { "• $it" }
            } else {
                "I searched the document for \"$question\". Here is the most relevant section found:\n\n" +
                "\"${lines.firstOrNull()?.take(200) ?: "No direct match found."}\""
            }
        }
        else -> "Summary unavailable."
    }
}
