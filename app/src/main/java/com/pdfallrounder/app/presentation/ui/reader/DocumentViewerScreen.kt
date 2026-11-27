package com.pdfallrounder.app.presentation.ui.reader

import com.pdfallrounder.app.R

import android.annotation.SuppressLint
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.data.document.OfficeHtmlRenderer
import com.pdfallrounder.app.presentation.viewmodel.DocumentViewerViewModel
import java.io.File

/**
 * Full-screen viewer for Word, Excel, PowerPoint, CSV and text files.
 *
 * The document is rendered with its real formatting (see OfficeHtmlRenderer) and fills the
 * whole display — status and navigation bars are hidden. All viewer actions live in one
 * translucent floating button that fans out on tap, so nothing permanently covers the page.
 * Pinch to zoom, drag to pan in any direction; spreadsheets have Excel-style sheet tabs.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocumentViewerScreen(
    documentPath: String,
    onBack: () -> Unit,
    isPremium: Boolean = true,
    onUpgrade: () -> Unit = {},
    viewModel: DocumentViewerViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    var menuOpen by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatch by remember { mutableIntStateOf(0) }
    var matchCount by remember { mutableIntStateOf(0) }
    var darkMode by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(documentPath) { viewModel.load(documentPath) }

    HideSystemBars()

    BackHandler {
        when {
            menuOpen -> menuOpen = false
            showSearch -> { showSearch = false; webView?.clearMatches() }
            else -> onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopSpeaking()
            webView?.apply { stopLoading(); destroy() }
            webView = null
        }
    }

    val isSheet = state.kind == OfficeHtmlRenderer.Kind.SPREADSHEET
    val pageBg = when (state.kind) {
        OfficeHtmlRenderer.Kind.SLIDES -> Color(0xFF2B2B2E)
        OfficeHtmlRenderer.Kind.SPREADSHEET -> Color.White
        else -> Color(0xFFE3E3E6)
    }

    Box(Modifier.fillMaxSize().background(pageBg)) {
        val htmlPath = state.htmlPath
        when {
            state.isLoading -> Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.viewer_loading), color = Color(0xFF5F6368))
            }
            state.error != null -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(state.error!!, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.back)) }
            }
            htmlPath != null -> AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true // only used for sheet tabs / dark mode
                        settings.allowFileAccess = true
                        settings.allowContentAccess = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.textZoom = 100
                        settings.blockNetworkLoads = true
                        isVerticalScrollBarEnabled = true
                        isHorizontalScrollBarEnabled = true
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        webViewClient = object : WebViewClient() {
                            // Documents are read-only: never navigate away from the rendered page.
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                        }
                        setFindListener { active, count, _ ->
                            activeMatch = if (count == 0) 0 else active + 1
                            matchCount = count
                        }
                        loadUrl(Uri.fromFile(File(htmlPath)).toString())
                        webView = this
                    }
                },
                update = { view ->
                    val url = Uri.fromFile(File(htmlPath)).toString()
                    if (view.url != url) view.loadUrl(url)
                }
            )
            else -> {
                // Renderer unavailable for this file: fall back to the extracted text.
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxSize().background(Color.White),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    item { Text(state.text, color = Color(0xFF202124)) }
                }
            }
        }

        // Search bar slides in over the top edge of the document.
        AnimatedVisibility(
            visible = showSearch,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 6.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    TextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            if (it.isBlank()) { webView?.clearMatches(); matchCount = 0; activeMatch = 0 }
                            else webView?.findAllAsync(it)
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.search_text_hint)) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    if (searchQuery.isNotBlank()) {
                        Text(
                            "$activeMatch/$matchCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { webView?.findNext(false) }, enabled = matchCount > 0) {
                        Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.previous_page))
                    }
                    IconButton(onClick = { webView?.findNext(true) }, enabled = matchCount > 0) {
                        Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.next_page))
                    }
                    IconButton(onClick = {
                        showSearch = false; searchQuery = ""; webView?.clearMatches(); matchCount = 0
                    }) {
                        Icon(Icons.Default.Close, stringResource(R.string.close_search))
                    }
                }
            }
        }

        // File name chip, shown only while the tools are open so the page stays unobstructed.
        AnimatedVisibility(
            visible = menuOpen && !showSearch,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.78f),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            ) {
                Text(
                    state.fileName,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        val tools = buildList {
            add(ViewerTool(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.viewer_exit)) { onBack() })
            add(ViewerTool(Icons.Default.Search, stringResource(R.string.search), active = showSearch) {
                showSearch = !showSearch
                if (!showSearch) { webView?.clearMatches(); searchQuery = "" }
            })
            if (state.text.isNotBlank()) {
                add(
                    ViewerTool(
                        if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        stringResource(R.string.read_aloud),
                        active = isSpeaking
                    ) { viewModel.toggleSpeaking() }
                )
            }
            add(ViewerTool(Icons.Default.FitScreen, stringResource(R.string.viewer_zoom_reset)) {
                webView?.let { wv -> var guard = 0; while (wv.zoomOut() && guard++ < 30) { } }
            })
            add(ViewerTool(Icons.Default.DarkMode, stringResource(R.string.viewer_dark_mode), active = darkMode) {
                darkMode = !darkMode
                webView?.evaluateJavascript("document.documentElement.classList.toggle('dark', $darkMode)", null)
            })
            add(ViewerTool(Icons.Default.Print, stringResource(R.string.viewer_print)) {
                webView?.let { wv ->
                    val pm = context.getSystemService(android.content.Context.PRINT_SERVICE) as? PrintManager
                    val name = File(documentPath).nameWithoutExtension
                    pm?.print(name, wv.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
                }
            })
            add(ViewerTool(Icons.Default.Share, stringResource(R.string.share)) { shareFile(context, File(documentPath)) })
        }

        FloatingToolsMenu(
            expanded = menuOpen,
            onExpandedChange = { menuOpen = it },
            tools = tools,
            openLabel = stringResource(R.string.viewer_tools),
            closeLabel = stringResource(R.string.viewer_close_tools),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                // Sit above the Excel-style sheet tabs on spreadsheets.
                .padding(end = 16.dp, bottom = if (isSheet) 60.dp else 24.dp)
        )
    }
}

private fun shareFile(context: android.content.Context, file: File) {
    try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mimeType = when (file.extension.lowercase()) {
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> "*/*"
        }
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(intent, context.getString(R.string.share_via)))
    } catch (e: Exception) {
        android.util.Log.w("DocumentViewerScreen", "Share failed: ${e.message}")
    }
}
