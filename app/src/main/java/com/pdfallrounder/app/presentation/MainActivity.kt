package com.pdfallrounder.app.presentation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import com.pdfallrounder.app.data.local.preferences.ThemeMode
import com.pdfallrounder.app.data.local.preferences.ThemePreferences
import com.pdfallrounder.app.data.premium.BillingManager
import com.pdfallrounder.app.data.premium.PremiumRepository
import com.pdfallrounder.app.domain.model.DocumentType
import com.pdfallrounder.app.presentation.ui.chat.AiChatScreen
import com.pdfallrounder.app.presentation.ui.editor.PDFEditorScreen
import com.pdfallrounder.app.presentation.ui.merge.MergeSplitScreen
import com.pdfallrounder.app.presentation.ui.pagemanager.PageManagerScreen
import com.pdfallrounder.app.presentation.ui.paywall.PaywallScreen
import com.pdfallrounder.app.presentation.ui.trash.TrashBinScreen
import com.pdfallrounder.app.presentation.ui.reader.DocumentViewerScreen
import com.pdfallrounder.app.presentation.ui.reader.PDFReaderScreen
import com.pdfallrounder.app.presentation.ui.reader.ReaderScreen
import com.pdfallrounder.app.presentation.ui.scanner.PDFScannerScreen
import com.pdfallrounder.app.presentation.ui.settings.SettingsScreen
import com.pdfallrounder.app.presentation.ui.splash.SplashScreen
import com.pdfallrounder.app.presentation.ui.language.LanguageScreen
import com.pdfallrounder.app.presentation.security.BiometricHelper
import com.pdfallrounder.app.presentation.ui.ad.AdRemovalPopup
import com.pdfallrounder.app.presentation.ui.components.NewVersionPopup
import com.pdfallrounder.app.presentation.ui.converter.ImageToPdfScreen
import com.pdfallrounder.app.presentation.ui.converter.TextToPdfScreen
import com.pdfallrounder.app.presentation.ui.onboarding.OnboardingScreen
import com.pdfallrounder.app.presentation.ui.security.PDFSecurityScreen
import com.pdfallrounder.app.presentation.ui.security.SecurityMode
import com.pdfallrounder.app.presentation.ui.tools.SignatureScreen
import com.pdfallrounder.app.presentation.ui.tools.ToolsScreen
import com.pdfallrounder.app.presentation.viewmodel.FileListViewModel
import com.pdfallrounder.app.presentation.viewmodel.MergeSplitTab
import com.pdfallrounder.app.presentation.viewmodel.SettingsViewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

private sealed class Screen {
    data object Splash : Screen()
    data object Language : Screen()
    data object Onboarding : Screen()
    data object FileList : Screen()
    data object Tools : Screen()
    data object Recent : Screen()
    data object Bookmarks : Screen()
    data class Reader(val path: String) : Screen()
    data class Editor(val path: String) : Screen()
    data class DocumentViewer(val path: String) : Screen()
    data class PageManager(val path: String) : Screen()
    data object Scanner : Screen()
    data class MergeSplit(val initialTab: MergeSplitTab) : Screen()
    data object TrashBin : Screen()
    data object Settings : Screen()
    data object Paywall : Screen()
    data class AiChat(val path: String?) : Screen()
    data object ImageToPdf : Screen()
    data object TextToPdf : Screen()
    data object Signature : Screen()
    data object LockPdf : Screen()
    data object UnlockPdf : Screen()
}

/** Where system back should land for [screen], or null to exit the app. */
private fun Screen.backTarget(firstRun: Boolean): Screen? = when (this) {
    is Screen.Splash, is Screen.FileList -> null
    is Screen.Language -> if (firstRun) null else Screen.Settings
    is Screen.Onboarding -> Screen.Language
    is Screen.Recent, is Screen.Bookmarks, is Screen.Tools, is Screen.DocumentViewer,
    is Screen.Editor, is Screen.PageManager, is Screen.MergeSplit, is Screen.TrashBin,
    is Screen.Scanner, is Screen.Settings, is Screen.AiChat, is Screen.Paywall -> Screen.FileList
    is Screen.Reader -> Screen.Editor(path)
    is Screen.ImageToPdf, is Screen.TextToPdf, is Screen.Signature, is Screen.LockPdf,
    is Screen.UnlockPdf -> Screen.Tools
}

private val LightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFDD202A),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFFBC6C4),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF410002),
    secondary = androidx.compose.ui.graphics.Color(0xFF03DAC6),
    background = androidx.compose.ui.graphics.Color(0xFFFAFAFA),
    surface = androidx.compose.ui.graphics.Color.White,
    error = androidx.compose.ui.graphics.Color(0xFFB00020)
)

private val DarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFDD202A),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF410002),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFBC6C4),
    secondary = androidx.compose.ui.graphics.Color(0xFF03DAC6),
    background = androidx.compose.ui.graphics.Color(0xFF1C1B1F),
    surface = androidx.compose.ui.graphics.Color(0xFF2D2D30),
    error = androidx.compose.ui.graphics.Color(0xFFCF6679)
)

private val AmoledColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFDD202A),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF410002),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFBC6C4),
    secondary = androidx.compose.ui.graphics.Color(0xFF03DAC6),
    background = androidx.compose.ui.graphics.Color(0xFF000000),
    surface = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF1C1C1E),
    onBackground = androidx.compose.ui.graphics.Color(0xFFE1E1E1),
    onSurface = androidx.compose.ui.graphics.Color(0xFFE1E1E1),
    error = androidx.compose.ui.graphics.Color(0xFFCF6679)
)

class MainActivity : FragmentActivity() {

    override fun onResume() {
        super.onResume()
        InAppReviewManager.currentActivity = this
    }

    private val fileListViewModel: FileListViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()
    private val themePreferences by lazy { ThemePreferences(this) }
    private val premiumRepository by lazy { PremiumRepository(applicationContext) }
    private val billingManager by lazy {
        BillingManager(applicationContext, premiumRepository) {
            lifecycleScope.launch { premiumRepository.unlockPremium() }
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
        fileListViewModel.onPermissionResult(granted)
    }

    // API 24-29: READ_EXTERNAL_STORAGE is a runtime permission — request it
    // directly; the MANAGE_EXTERNAL_STORAGE settings page does not exist there.
    private val readStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        fileListViewModel.onPermissionResult(granted)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // First-run window for the in-app review gate (FR-006).
        InAppReviewManager.recordLaunch(this)
        // FR-009: never prompt users who installed via an ad click (Play policy).
        InAppReviewManager.checkAdClickSource(this)
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val themeMode by themePreferences.themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
            val (isDark, useAmoled) = when (themeMode) {
                ThemeMode.LIGHT -> false to false
                ThemeMode.DARK -> true to false
                ThemeMode.AMOLED -> true to true
                ThemeMode.SYSTEM -> isSystemInDarkTheme() to false
            }

            val colorScheme = when {
                useAmoled -> AmoledColors
                isDark -> DarkColors
                else -> LightColors
            }

            MaterialTheme(colorScheme = colorScheme) {
                AppContent(windowSizeClass)
            }
        }
    }

    @Composable
    private fun AppContent(windowSizeClass: WindowSizeClass) {
        var screen by remember { mutableStateOf<Screen>(Screen.Splash) }
        var showAdPopup by remember { mutableStateOf(false) }
        var showUpdatePopup by remember { mutableStateOf(false) }
        
        val showBottomNav = screen in listOf(Screen.FileList, Screen.Recent, Screen.Bookmarks, Screen.Tools)
        val useNavRail = showBottomNav && windowSizeClass.widthSizeClass > WindowWidthSizeClass.Compact

        val permissionGranted by fileListViewModel.storagePermissionGranted.collectAsState()
        val documents by fileListViewModel.documents.collectAsState()
        val isScanning by fileListViewModel.isScanning.collectAsState()
        val favoriteCount by fileListViewModel.favoriteCount.collectAsState()
        val isPremium by premiumRepository.isPremiumOrTrial.collectAsState(initial = false)
        val isEligibleForDiscount by premiumRepository.isEligibleForFirstTimeDiscount.collectAsState(initial = true)
        val first500PromoAvailable by premiumRepository.isFirst500PromoAvailable.collectAsState(initial = false)
        val isFirstRun by themePreferences.isFirstRunFlow.collectAsState(initial = true)
        val biometricEnabled by themePreferences.biometricLockEnabledFlow.collectAsState(initial = false)

        fun checkBiometricAndNavigate(target: Screen, onNavigate: (Screen) -> Unit) {
            if (biometricEnabled && BiometricHelper.isAvailable(this)) {
                BiometricHelper.authenticate(
                    this as FragmentActivity,
                    onSuccess = { onNavigate(target) },
                    onFailure = { /* Handle error/cancel */ }
                )
            } else {
                onNavigate(target)
            }
        }
        
        var trialStarted by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            trialStarted = premiumRepository.hasStartedTrial()
        }

        LaunchedEffect(permissionGranted) {
            if (!permissionGranted && screen !in listOf(Screen.Splash, Screen.Language, Screen.Onboarding)) {
                requestStoragePermission()
            }
        }

        // System back: land on the same destination as the screen's own back
        // button instead of exiting the app from a nested tool/editor screen.
        BackHandler(enabled = screen.backTarget(isFirstRun) != null) {
            screen.backTarget(isFirstRun)?.let { screen = it }
        }

        Scaffold(
            bottomBar = {
                if (showBottomNav && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = screen == Screen.FileList,
                            onClick = { screen = Screen.FileList },
                            icon = { Icon(Icons.Default.Description, "All files") },
                            label = { Text("All files") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationBarItem(
                            selected = screen == Screen.Recent,
                            onClick = { screen = Screen.Recent },
                            icon = { Icon(Icons.Default.History, "Recent") },
                            label = { Text("Recent") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationBarItem(
                            selected = screen == Screen.Bookmarks,
                            onClick = { screen = Screen.Bookmarks },
                            icon = { Icon(Icons.Default.BookmarkBorder, "Bookmarks") },
                            label = { Text("Bookmarks") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationBarItem(
                            selected = screen == Screen.Tools,
                            onClick = { screen = Screen.Tools },
                            icon = { Icon(Icons.Default.Widgets, "Tools") },
                            label = { Text("Tools") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            if (showAdPopup) {
                AdRemovalPopup(
                    onDismiss = { showAdPopup = false },
                    onUpgrade = { 
                        showAdPopup = false
                        screen = Screen.Paywall 
                    }
                )
            }
            
            if (showUpdatePopup) {
                NewVersionPopup(
                    versionName = "v 2.1.3",
                    onDismiss = { showUpdatePopup = false },
                    onUpdate = { /* Open Play Store */ }
                )
            }

            androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Icon(
                                Icons.Default.Description,
                                null,
                                tint = Color.Red,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    ) {
                        NavigationRailItem(
                            selected = screen == Screen.FileList,
                            onClick = { screen = Screen.FileList },
                            icon = { Icon(Icons.Default.Description, "All files") },
                            label = { Text("All files") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationRailItem(
                            selected = screen == Screen.Recent,
                            onClick = { screen = Screen.Recent },
                            icon = { Icon(Icons.Default.History, "Recent") },
                            label = { Text("Recent") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationRailItem(
                            selected = screen == Screen.Bookmarks,
                            onClick = { screen = Screen.Bookmarks },
                            icon = { Icon(Icons.Default.BookmarkBorder, "Bookmarks") },
                            label = { Text("Bookmarks") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                        NavigationRailItem(
                            selected = screen == Screen.Tools,
                            onClick = { screen = Screen.Tools },
                            icon = { Icon(Icons.Default.Widgets, "Tools") },
                            label = { Text("Tools") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(innerPadding),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (val current = screen) {
                    is Screen.Splash -> {
                        SplashScreen(onFinished = { 
                            screen = if (isFirstRun) Screen.Language else Screen.FileList
                        })
                    }
                    is Screen.Language -> {
                        LanguageScreen(onFinished = { screen = Screen.Onboarding })
                    }
                    is Screen.Onboarding -> {
                        OnboardingScreen(onFinished = { 
                            lifecycleScope.launch { themePreferences.setFirstRunCompleted() }
                            screen = Screen.FileList 
                        })
                    }
                    is Screen.FileList -> {
                        ReaderScreen(
                            documents = documents,
                            isScanning = isScanning,
                            onOpenDocument = { doc ->
                                fileListViewModel.markOpened(doc)
                                screen = if (DocumentType.fromFileName(doc.fileName) == DocumentType.PDF) {
                                    Screen.Editor(doc.path)
                                } else {
                                    Screen.DocumentViewer(doc.path)
                                }
                            },
                            onRefresh = { fileListViewModel.triggerScan() },
                            onSearchQuery = { fileListViewModel.setSearchQuery(it) },
                            onOpenScanner = { screen = Screen.Scanner },
                            onOpenSettings = { screen = Screen.Settings },
                            onOpenMergeSplit = { screen = Screen.MergeSplit(MergeSplitTab.MERGE) },
                            onOpenTrash = { screen = Screen.TrashBin },
                            onOpenAI = { screen = Screen.AiChat(null) },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onOpenPageManager = { doc -> screen = Screen.PageManager(doc.path) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            favoriteCount = favoriteCount,
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.Recent -> {
                        ReaderScreen(
                            documents = documents.sortedByDescending { it.lastOpenedAt }.take(10),
                            isScanning = isScanning,
                            onOpenDocument = { doc ->
                                fileListViewModel.markOpened(doc)
                                screen = Screen.Editor(doc.path)
                            },
                            onRefresh = { fileListViewModel.triggerScan() },
                            onSearchQuery = { fileListViewModel.setSearchQuery(it) },
                            onOpenScanner = { screen = Screen.Scanner },
                            onOpenSettings = { screen = Screen.Settings },
                            onOpenMergeSplit = { screen = Screen.MergeSplit(MergeSplitTab.MERGE) },
                            onOpenTrash = { screen = Screen.TrashBin },
                            onOpenAI = { screen = Screen.AiChat(null) },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            favoriteCount = favoriteCount,
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.Bookmarks -> {
                        ReaderScreen(
                            documents = documents.filter { it.isFavorite },
                            isScanning = isScanning,
                            onOpenDocument = { doc ->
                                fileListViewModel.markOpened(doc)
                                screen = Screen.Editor(doc.path)
                            },
                            onRefresh = { fileListViewModel.triggerScan() },
                            onSearchQuery = { fileListViewModel.setSearchQuery(it) },
                            onOpenScanner = { screen = Screen.Scanner },
                            onOpenSettings = { screen = Screen.Settings },
                            onOpenMergeSplit = { screen = Screen.MergeSplit(MergeSplitTab.MERGE) },
                            onOpenTrash = { screen = Screen.TrashBin },
                            onOpenAI = { screen = Screen.AiChat(null) },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            favoriteCount = favoriteCount,
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.Tools -> {
                        ToolsScreen(
                            onBack = { screen = Screen.FileList },
                            onOpenScanner = { screen = Screen.Scanner },
                            onOpenMerge = { screen = Screen.MergeSplit(MergeSplitTab.MERGE) },
                            onOpenSplit = { screen = Screen.MergeSplit(MergeSplitTab.SPLIT) },
                            onOpenAI = { screen = Screen.AiChat(null) },
                            onOpenImageToPdf = { screen = Screen.ImageToPdf },
                            onOpenTextToPdf = { screen = Screen.TextToPdf },
                            onOpenSignature = { screen = Screen.Signature },
                            onOpenLock = { 
                                checkBiometricAndNavigate(Screen.LockPdf) { screen = it }
                            },
                            onOpenUnlock = { 
                                checkBiometricAndNavigate(Screen.UnlockPdf) { screen = it }
                            },
                            onOpenTrash = { 
                                checkBiometricAndNavigate(Screen.TrashBin) { screen = it }
                            },
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.ImageToPdf -> {
                        ImageToPdfScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfCreated = { path ->
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.TextToPdf -> {
                        TextToPdfScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfCreated = { path ->
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.Signature -> {
                        SignatureScreen(
                            onBack = { screen = Screen.Tools },
                            onSignatureSaved = { path ->
                                // For now, just go back to tools or show a success toast
                                screen = Screen.Tools
                            }
                        )
                    }
                    is Screen.LockPdf -> {
                        PDFSecurityScreen(
                            mode = SecurityMode.LOCK,
                            onBack = { screen = Screen.Tools },
                            onPdfProcessed = { path ->
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.UnlockPdf -> {
                        PDFSecurityScreen(
                            mode = SecurityMode.UNLOCK,
                            onBack = { screen = Screen.Tools },
                            onPdfProcessed = { path ->
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.Reader -> {
                        PDFReaderScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.Editor(current.path) },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.DocumentViewer -> {
                        DocumentViewerScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.FileList },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.Editor -> {
                        PDFEditorScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.FileList },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall },
                            onOpenReader = { screen = Screen.Reader(current.path) }
                        )
                    }
                    is Screen.PageManager -> {
                        PageManagerScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.FileList }
                        )
                    }
                    is Screen.MergeSplit -> {
                        MergeSplitScreen(
                            initialTab = current.initialTab,
                            onBack = { screen = Screen.FileList },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall }
                        )
                    }
                    is Screen.TrashBin -> {
                        TrashBinScreen(
                            onBack = { screen = Screen.FileList },
                            onRestored = { fileListViewModel.triggerScan() }
                        )
                    }
                    is Screen.Scanner -> {
                        PDFScannerScreen(
                            onBack = { screen = Screen.FileList },
                            onPdfCreated = { path ->
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.Settings -> {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onUpgrade = { screen = Screen.Paywall },
                            onOpenTrash = { checkBiometricAndNavigate(Screen.TrashBin) { screen = it } },
                            onOpenLanguage = { screen = Screen.Language },
                            onOpenPrivacy = {
                                runCatching {
                                    startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://dingdongames-ship-it.github.io/pdf-all-rounder/")
                                        )
                                    )
                                }
                            },
                            onOpenTerms = {
                                runCatching {
                                    startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://dingdongames-ship-it.github.io/pdf-all-rounder/terms.html")
                                        )
                                    )
                                }
                            },
                            onShareApp = {
                                runCatching {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "PDF All Rounder — Reader, Editor, Scanner & Converter. " +
                                                "https://play.google.com/store/apps/details?id=com.pdfallrounder.app"
                                        )
                                    }
                                    startActivity(Intent.createChooser(send, "Share app"))
                                }
                            },
                            onRateApp = {
                                runCatching {
                                    startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://play.google.com/store/apps/details?id=com.pdfallrounder.app")
                                        )
                                    )
                                }
                            },
                            onBack = {
                                fileListViewModel.onPermissionResult(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        Environment.isExternalStorageManager()
                                    } else {
                                        true
                                    }
                                )
                                screen = Screen.FileList
                            }
                        )
                    }
                    is Screen.AiChat -> {
                        AiChatScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.FileList }
                        )
                    }
                    is Screen.Paywall -> {
                        PaywallScreen(
                            onBack = { screen = Screen.FileList },
                            onSubscribeMonthly = {
                                val pid = if (isEligibleForDiscount) PremiumRepository.SUB_MONTHLY_DISCOUNTED else PremiumRepository.SUB_MONTHLY
                                billingManager.launchPurchase(this@MainActivity, pid)
                            },
                            onSubscribeYearly = {
                                val pid = if (isEligibleForDiscount) PremiumRepository.SUB_YEARLY_DISCOUNTED else PremiumRepository.SUB_YEARLY
                                billingManager.launchPurchase(this@MainActivity, pid)
                            },
                            onStartTrial = {
                                lifecycleScope.launch {
                                    premiumRepository.startTrial()
                                    trialStarted = true
                                    screen = Screen.FileList
                                }
                            },
                            onRestore = { billingManager.restorePurchases() },
                            onClaimFirst500 = {
                                lifecycleScope.launch {
                                    premiumRepository.claimFirst500Promo()
                                    screen = Screen.FileList
                                }
                            },
                            trialAlreadyStarted = trialStarted,
                            isEligibleForDiscount = isEligibleForDiscount,
                            first500PromoAvailable = first500PromoAvailable
                        )
                    }
                }
            }
        }
    }
}

    override fun onStart() {
        super.onStart()
        billingManager.connect()
    }

    override fun onStop() {
        billingManager.disconnect()
        InAppReviewManager.currentActivity = null
        super.onStop()
    }

    /**
     * Share a document via the system share sheet, using FileProvider so the
     * receiving app can read it (same pattern as DocumentViewerScreen).
     */
    private fun shareDocument(doc: com.pdfallrounder.app.domain.model.PDFDocument) {
        val file = java.io.File(doc.path)
        if (!file.exists()) return
        val uri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        val mimeType = when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share ${doc.fileName}"))
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${packageName}")
            )
            storagePermissionLauncher.launch(intent)
        } else {
            readStoragePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
