package com.pdfallrounder.app.presentation

import android.Manifest
import com.pdfallrounder.app.BuildConfig
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import com.pdfallrounder.app.presentation.ui.devtools.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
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
import com.pdfallrounder.app.presentation.ui.editor.PDFEditorScreen
import com.pdfallrounder.app.presentation.ui.merge.MergeSplitScreen
import com.pdfallrounder.app.presentation.ui.pagemanager.PageManagerScreen
import com.pdfallrounder.app.presentation.ui.paywall.PaywallScreen
import com.pdfallrounder.app.presentation.ui.trash.TrashBinScreen
import com.pdfallrounder.app.presentation.ui.batch.BatchCompressScreen
import com.pdfallrounder.app.presentation.ui.reader.ListenPdfScreen
import com.pdfallrounder.app.presentation.ui.reader.DocumentViewerScreen
import com.pdfallrounder.app.presentation.ui.reader.PDFReaderScreen
import com.pdfallrounder.app.presentation.ui.reader.ReaderScreen
import com.pdfallrounder.app.presentation.ui.ai.AiDocumentAssistantScreen
import com.pdfallrounder.app.presentation.ui.scanner.PDFScannerScreen

import com.pdfallrounder.app.presentation.ui.settings.SettingsScreen
import com.pdfallrounder.app.presentation.ui.splash.LottieSplashScreen
import com.pdfallrounder.app.presentation.ui.language.LanguageScreen
import com.pdfallrounder.app.presentation.security.AuthManager
import com.pdfallrounder.app.presentation.security.BiometricHelper
import com.pdfallrounder.app.presentation.ui.auth.LockScreen
import com.pdfallrounder.app.presentation.ui.ad.AdRemovalPopup
import com.pdfallrounder.app.presentation.ui.ad.InterstitialAdManager
import com.pdfallrounder.app.presentation.ui.components.NewVersionPopup
import com.pdfallrounder.app.presentation.ui.converter.ImageToPdfScreen
import com.pdfallrounder.app.presentation.ui.converter.TextToPdfScreen
import com.pdfallrounder.app.presentation.ui.converter.PdfToImageScreen
import com.pdfallrounder.app.presentation.ui.converter.PdfCompressScreen
import com.pdfallrounder.app.presentation.ui.converter.PdfToOfficeScreen
import com.pdfallrounder.app.presentation.ui.batch.BatchMergeScreen
import com.pdfallrounder.app.presentation.ui.onboarding.OnboardingScreen
import com.pdfallrounder.app.presentation.ui.permission.PermissionGateScreen
import com.pdfallrounder.app.presentation.permission.StoragePermissionHelper
import com.pdfallrounder.app.presentation.ui.security.PDFSecurityScreen
import com.pdfallrounder.app.presentation.ui.security.SecurityMode
import com.pdfallrounder.app.presentation.ui.tools.AddPageNumbersScreen
import com.pdfallrounder.app.presentation.ui.tools.CropPagesScreen
import com.pdfallrounder.app.presentation.ui.tools.EditBookmarksScreen
import com.pdfallrounder.app.presentation.ui.tools.FlattenScreen
import com.pdfallrounder.app.presentation.ui.tools.RedactScreen
import com.pdfallrounder.app.presentation.ui.tools.RemoveBlankPagesScreen
import com.pdfallrounder.app.presentation.ui.tools.PdfMetadataScreen
import com.pdfallrounder.app.presentation.ui.tools.SignatureScreen
import com.pdfallrounder.app.presentation.ui.tools.ToolsScreen
import com.pdfallrounder.app.presentation.ui.tools.WatermarkStampScreen
import com.pdfallrounder.app.presentation.viewmodel.FileListViewModel
import com.pdfallrounder.app.presentation.viewmodel.MergeSplitTab
import com.pdfallrounder.app.presentation.viewmodel.SettingsViewModel
import com.pdfallrounder.app.ui.theme.PDFAllRounderTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal sealed class Screen {
    data object Splash : Screen()
    data object Language : Screen()
    data object Onboarding : Screen()
    data object FileList : Screen()
    data object Tools : Screen()
    data object Recent : Screen()
    data object Bookmarks : Screen()
    data class Reader(val path: String, val openForms: Boolean = false) : Screen()
    data class Editor(val path: String, val startImagePlacement: Boolean = false) : Screen()
    data class DocumentViewer(val path: String) : Screen()
    data class PageManager(val path: String) : Screen()
    data object Scanner : Screen()
    data class MergeSplit(val initialTab: MergeSplitTab) : Screen()
    data object TrashBin : Screen()
    data object Settings : Screen()
    data object Paywall : Screen()
    data object ImageToPdf : Screen()
    data object TextToPdf : Screen()
    data object Signature : Screen()
    data object LockPdf : Screen()
    data object UnlockPdf : Screen()
    data object PdfToImage : Screen()
    data object CompressPdf : Screen()
    data object PdfToText : Screen()
    data object BatchMerge : Screen()
    data object BatchCompress : Screen()
    data object AppLock : Screen()
    data class ListenPdf(val path: String) : Screen()
    data object FileToPdf : Screen()
    data object EditMetadata : Screen()
    data object AddPageNumbers : Screen()
    data object WatermarkStamp : Screen()
    data class AiAssistant(val path: String) : Screen()
    data object Redact : Screen()
    data object Flatten : Screen()
    data object CropPages : Screen()
    data object RemoveBlankPages : Screen()
    data object EditBookmarks : Screen()
    data object DevTools : Screen()
    data class DevTool(val id: DevToolId) : Screen()
}

/** Where system back should land for [screen], or null to exit the app. */
internal fun Screen.backTarget(firstRun: Boolean): Screen? = when (this) {
    is Screen.Splash, is Screen.FileList, is Screen.AppLock -> null
    is Screen.Language -> if (firstRun) null else Screen.Settings
    is Screen.Onboarding -> Screen.Language
    is Screen.Recent, is Screen.Bookmarks, is Screen.Tools, is Screen.DocumentViewer,
    is Screen.Editor, is Screen.PageManager, is Screen.MergeSplit, is Screen.TrashBin,
    is Screen.Scanner, is Screen.Settings, is Screen.Paywall, is Screen.AiAssistant -> Screen.FileList
    is Screen.Reader -> Screen.Editor(path)
    is Screen.ImageToPdf, is Screen.TextToPdf, is Screen.Signature, is Screen.LockPdf,
    is Screen.UnlockPdf, is Screen.PdfToImage, is Screen.CompressPdf, is Screen.PdfToText,
    is Screen.BatchMerge, is Screen.BatchCompress, is Screen.ListenPdf, is Screen.FileToPdf,
    is Screen.EditMetadata, is Screen.AddPageNumbers, is Screen.WatermarkStamp,
    is Screen.Redact, is Screen.Flatten, is Screen.CropPages, is Screen.RemoveBlankPages,
    is Screen.EditBookmarks -> Screen.Tools
    is Screen.DevTools -> Screen.Tools
    is Screen.DevTool -> Screen.DevTools
}

// Theme colors moved to ui/theme/Theme.kt — uses Dynamic Color (Monet) on Android 12+
// with brand color override and full AMOLED support.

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
        BillingManager(
            applicationContext,
            premiumRepository,
            onPremiumExpired = { lifecycleScope.launch { premiumRepository.revokePaidPremium() } }
        ) {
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

        // Ads: ask for consent where the law requires it (EEA/UK/CH). AdMob starts and the
        // first interstitial preloads only once consent allows ads.
        ConsentManager.requestConsent(this)
        InterstitialAdManager.initialize(applicationContext)

        // ── Auth lifecycle observer ──
        lifecycle.addObserver(object : LifecycleEventObserver {
            override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                when (event) {
                    Lifecycle.Event.ON_RESUME -> AuthManager.onAppForegrounded()
                    Lifecycle.Event.ON_PAUSE -> AuthManager.onAppBackgrounded()
                    else -> {}
                }
            }
        })

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val themeMode by themePreferences.themeModeFlow.collectAsState(initial = ThemeMode.SYSTEM)
            val isDark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val useAmoled = themeMode == ThemeMode.AMOLED

            // Phase 4.1: Material 3 theme with Dynamic Color (Monet) on Android 12+
            PDFAllRounderTheme(
                darkTheme = isDark,
                amoledMode = useAmoled
            ) {
                AppContent(windowSizeClass)
            }
        }
    }

    @Composable
    private fun AppContent(windowSizeClass: WindowSizeClass) {
        var screen by remember { mutableStateOf<Screen>(Screen.Splash) }
        var showAdPopup by remember { mutableStateOf(false) }
        var showUpdatePopup by remember { mutableStateOf(false) }
        val isAppLocked by AuthManager.isLocked.collectAsState()

        // Sync auth settings from preferences → AuthManager on first composition
        LaunchedEffect(Unit) {
            val appLockEnabled = themePreferences.appLockEnabledFlow.first()
            val lockTimeout = themePreferences.lockTimeoutFlow.first()
            AuthManager.appLockEnabled = appLockEnabled
            AuthManager.timeoutDuration = lockTimeout
            if (AuthManager.shouldStartLocked() && screen !is Screen.Splash && screen !is Screen.Language && screen !is Screen.Onboarding) {
                screen = Screen.AppLock
            }
        }
        
        // Phase 4.2: Simplified 3-tab bottom navigation
        val showBottomNav = screen in listOf(Screen.FileList, Screen.Tools, Screen.Settings)
        val useNavRail = showBottomNav && windowSizeClass.widthSizeClass > WindowWidthSizeClass.Compact

        val permissionGranted by fileListViewModel.storagePermissionGranted.collectAsState()
        // The user chose to use the app without All files access (picker-only library).
        var continueWithoutStorageAccess by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        val documents by fileListViewModel.documents.collectAsState()
        val isScanning by fileListViewModel.isScanning.collectAsState()
        val favoriteCount by fileListViewModel.favoriteCount.collectAsState()
        val isPremium by premiumRepository.isPremiumOrTrial.collectAsState(initial = false)
        val isEligibleForDiscount by premiumRepository.isEligibleForFirstTimeDiscount.collectAsState(initial = true)
        val playPrices by billingManager.prices.collectAsState()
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

        // Storage Access Framework picker: lets users browse the device file
        // system and open ANY supported document, no All-Files-Access needed.
        fun openPickedDocument(uri: Uri) {
            val name = runCatching {
                contentResolver.query(
                    uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()

            lifecycleScope.launch {
                val doc = fileListViewModel.importDocument(uri, name)
                if (doc == null) {
                    android.widget.Toast.makeText(
                        this@MainActivity, "Couldn't open that file", android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                fileListViewModel.markOpened(doc)
                screen = if (DocumentType.fromFileName(doc.fileName) == DocumentType.PDF) {
                    Screen.Editor(doc.path)
                } else {
                    Screen.DocumentViewer(doc.path)
                }
            }
        }

        val openDocumentLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri -> uri?.let(::openPickedDocument) }

        // MIME types the app can open (PDF, Office docs, text, images).
        fun launchDocumentPicker() {
            openDocumentLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-powerpoint",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "text/plain",
                    "image/*"
                )
            )
        }

        val openAiDocumentLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            uri?.let { pickedUri ->
                val name = runCatching {
                    contentResolver.query(
                        pickedUri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null, null, null
                    )?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()

                lifecycleScope.launch {
                    val doc = fileListViewModel.importDocument(pickedUri, name)
                    if (doc != null) {
                        fileListViewModel.markOpened(doc)
                        screen = Screen.AiAssistant(doc.path)
                    } else {
                        android.widget.Toast.makeText(
                            this@MainActivity, "Couldn't open that file", android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        fun launchAiDocumentPicker() {
            openAiDocumentLauncher.launch(arrayOf("application/pdf"))
        }

        // Tools-screen shortcuts: pick a PDF, import it, then open the reader (Fill form)
        // or the editor straight into image placement (Add image).
        var pdfShortcutIsFillForm by remember { mutableStateOf(true) }
        val openPdfShortcutLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            uri?.let { pickedUri ->
                val name = runCatching {
                    contentResolver.query(
                        pickedUri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null, null, null
                    )?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()

                lifecycleScope.launch {
                    val doc = fileListViewModel.importDocument(pickedUri, name)
                    if (doc != null) {
                        fileListViewModel.markOpened(doc)
                        screen = if (pdfShortcutIsFillForm) {
                            Screen.Reader(doc.path, openForms = true)
                        } else {
                            Screen.Editor(doc.path, startImagePlacement = true)
                        }
                    } else {
                        android.widget.Toast.makeText(
                            this@MainActivity, getString(com.pdfallrounder.app.R.string.tool_open_file_failed), android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        fun launchPdfShortcutPicker(fillForm: Boolean) {
            pdfShortcutIsFillForm = fillForm
            openPdfShortcutLauncher.launch(arrayOf("application/pdf"))
        }

        // Permission gate is now visible in the FileList composable below.
        // No silent auto-launch of Settings page.

        // System back: land on the same destination as the screen's own back
        // button instead of exiting the app from a nested tool/editor screen.
        BackHandler(enabled = screen.backTarget(isFirstRun) != null) {
            screen.backTarget(isFirstRun)?.let { screen = it }
        }

        Scaffold(
            bottomBar = {
                if (showBottomNav && !useNavRail) {
                    // Phase 4.1: Glassmorphism bottom navigation bar
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                    ) {
                        NavigationBarItem(
                            selected = screen == Screen.FileList,
                            onClick = { screen = Screen.FileList },
                            icon = { Icon(Icons.Default.Home, "Home") },
                            label = { Text("Home") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationBarItem(
                            selected = screen == Screen.Tools,
                            onClick = { screen = Screen.Tools },
                            icon = { Icon(Icons.Default.Widgets, "Tools") },
                            label = { Text("Tools") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationBarItem(
                            selected = screen == Screen.Settings,
                            onClick = { screen = Screen.Settings },
                            icon = { Icon(Icons.Default.Settings, "Settings") },
                            label = { Text("Settings") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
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
                    versionName = "v ${BuildConfig.VERSION_NAME}",
                    onDismiss = { showUpdatePopup = false },
                    onUpdate = { /* Open Play Store */ }
                )
            }

            androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    // Phase 4.2: 3-tab NavigationRail matching bottom nav
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Icon(
                                Icons.Default.Description,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    ) {
                        NavigationRailItem(
                            selected = screen == Screen.FileList,
                            onClick = { screen = Screen.FileList },
                            icon = { Icon(Icons.Default.Home, "Home") },
                            label = { Text("Home") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = screen == Screen.Tools,
                            onClick = { screen = Screen.Tools },
                            icon = { Icon(Icons.Default.Widgets, "Tools") },
                            label = { Text("Tools") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = screen == Screen.Settings,
                            onClick = { screen = Screen.Settings },
                            icon = { Icon(Icons.Default.Settings, "Settings") },
                            label = { Text("Settings") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(innerPadding).consumeWindowInsets(innerPadding),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (val current = screen) {
                    is Screen.Splash -> {
                        LottieSplashScreen(onFinished = {
                            if (isFirstRun) {
                                screen = Screen.Language
                            } else if (AuthManager.shouldStartLocked()) {
                                screen = Screen.AppLock
                            } else {
                                screen = Screen.FileList
                            }
                        })
                    }
                    is Screen.AppLock -> {
                        LockScreen(
                            onUnlocked = { screen = Screen.FileList }
                        )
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
                        if (!permissionGranted && !continueWithoutStorageAccess) {
                            PermissionGateScreen(
                                onRequestPermission = { requestStoragePermission() },
                                onOpenSettings = {
                                    startActivity(StoragePermissionHelper.createSettingsIntent(this@MainActivity))
                                },
                                onPickFile = { launchDocumentPicker() },
                                onContinueWithoutAccess = { continueWithoutStorageAccess = true }
                            )
                        } else {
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
                            onOpenAI = { launchAiDocumentPicker() },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onOpenPageManager = { doc -> screen = Screen.PageManager(doc.path) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            onDuplicateDocument = { doc -> fileListViewModel.duplicateDocument(doc) },
                            onBrowseFiles = { launchDocumentPicker() },
                            favoriteCount = favoriteCount,
                            isPremium = isPremium,                            onUpgrade = { screen = Screen.Paywall }
                        )
                        } // end else permissionGranted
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
                            onOpenAI = { launchAiDocumentPicker() },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            onDuplicateDocument = { doc -> fileListViewModel.duplicateDocument(doc) },
                            onBrowseFiles = { launchDocumentPicker() },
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
                            onOpenAI = { launchAiDocumentPicker() },
                            onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                            onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },                            onRenameDocument = { doc, newName -> fileListViewModel.rename(doc, newName) },
                            onShareDocument = { doc -> shareDocument(doc) },
                            onDuplicateDocument = { doc -> fileListViewModel.duplicateDocument(doc) },
                            onBrowseFiles = { launchDocumentPicker() },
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
                            onOpenAI = { launchAiDocumentPicker() },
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
                            onUpgrade = { screen = Screen.Paywall },
                            onOpenPdfToImage = { screen = Screen.PdfToImage },
                            onOpenCompressPdf = { screen = Screen.CompressPdf },
                            onOpenPdfToText = { screen = Screen.PdfToText },
                            onOpenBatchMerge = { screen = Screen.BatchMerge },
                            onOpenBatchCompress = { screen = Screen.BatchCompress },
                            onOpenListenPdf = { screen = Screen.ListenPdf("default") },
                            onOpenPrintPdf = { /* Handled in reader menu */ },
                            onOpenFileToPdf = { screen = Screen.FileToPdf },
                            onOpenEditMetadata = { screen = Screen.EditMetadata },
                            onOpenAddPageNumbers = { screen = Screen.AddPageNumbers },
                            onOpenWatermarkStamp = { screen = Screen.WatermarkStamp },
                            onOpenRedact = { screen = Screen.Redact },
                            onOpenFlatten = { screen = Screen.Flatten },
                            onOpenCrop = { screen = Screen.CropPages },
                            onOpenRemoveBlank = { screen = Screen.RemoveBlankPages },
                            onOpenEditBookmarks = { screen = Screen.EditBookmarks },
                            onOpenFillForm = { launchPdfShortcutPicker(fillForm = true) },
                            onOpenAddImage = { launchPdfShortcutPicker(fillForm = false) },
                            onOpenDevTools = { screen = Screen.DevTools }
                        )
                    }
                    is Screen.ImageToPdf -> {
                        ImageToPdfScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfCreated = { path ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "image_to_pdf"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.TextToPdf -> {
                        TextToPdfScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfCreated = { path ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "text_to_pdf"
                                ) {
                                    screen = Screen.FileList
                                }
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
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "lock_pdf"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.UnlockPdf -> {
                        PDFSecurityScreen(
                            mode = SecurityMode.UNLOCK,
                            onBack = { screen = Screen.Tools },
                            onPdfProcessed = { path ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "unlock_pdf"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.PdfToImage -> {
                        PdfToImageScreen(
                            onBack = { screen = Screen.Tools }
                        )
                    }
                    is Screen.CompressPdf -> {
                        PdfCompressScreen(
                            onBack = { screen = Screen.Tools }
                        )
                    }
                    is Screen.EditMetadata -> {
                        PdfMetadataScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfSaved = { fileListViewModel.triggerScan() }
                        )
                    }
                    is Screen.AddPageNumbers -> {
                        AddPageNumbersScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfSaved = { fileListViewModel.triggerScan() }
                        )
                    }
                    is Screen.WatermarkStamp -> {
                        WatermarkStampScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfSaved = { fileListViewModel.triggerScan() }
                        )
                    }
                    is Screen.PdfToText -> {
                        PdfToOfficeScreen(
                            onBack = { screen = Screen.Tools }
                        )
                    }
                    is Screen.BatchMerge -> {
                        BatchMergeScreen(
                            onBack = { screen = Screen.Tools },
                            onMergeComplete = {
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "batch_merge"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.BatchCompress -> {
                        BatchCompressScreen(
                            onBack = { screen = Screen.Tools },
                            onCompressComplete = {
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "batch_compress"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.ListenPdf -> {
                        val totalCount = remember(current.path) {
                            var count = 1
                            try {
                                val doc = com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeOpenDocument(current.path)
                                if (doc != 0L) {
                                    count = com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeGetPageCount(doc).coerceAtLeast(1)
                                    com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeCloseDocument(doc)
                                }
                            } catch (_: Exception) {}
                            count
                        }
                        ListenPdfScreen(
                            documentPath = current.path,
                            pageTextProvider = null,
                            totalPages = totalCount,
                            onBack = { screen = Screen.Editor(current.path) }
                        )
                    }
                    is Screen.FileToPdf -> {
                        ImageToPdfScreen(
                            onBack = { screen = Screen.Tools },
                            onPdfCreated = {
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "file_to_pdf"
                                ) {
                                    screen = Screen.FileList
                                }
                            }
                        )
                    }
                    is Screen.Redact -> {
                        RedactScreen(
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall },
                            onBack = { screen = Screen.Tools },
                            onOpenResult = { file ->
                                fileListViewModel.triggerScan()
                                screen = Screen.Reader(file.absolutePath)
                            },
                            onFinished = { _ ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "redact"
                                ) {
                                    screen = Screen.Tools
                                }
                            }
                        )
                    }
                    is Screen.Flatten -> {
                        FlattenScreen(
                            onBack = { screen = Screen.Tools },
                            onOpenResult = { file ->
                                fileListViewModel.triggerScan()
                                screen = Screen.Reader(file.absolutePath)
                            },
                            onFinished = { _ ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "flatten"
                                ) {
                                    screen = Screen.Tools
                                }
                            }
                        )
                    }
                    is Screen.CropPages -> {
                        CropPagesScreen(
                            onBack = { screen = Screen.Tools },
                            onOpenResult = { file ->
                                fileListViewModel.triggerScan()
                                screen = Screen.Reader(file.absolutePath)
                            },
                            onFinished = { _ ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "crop_pages"
                                ) {
                                    screen = Screen.Tools
                                }
                            }
                        )
                    }
                    is Screen.RemoveBlankPages -> {
                        RemoveBlankPagesScreen(
                            onBack = { screen = Screen.Tools },
                            onOpenResult = { file ->
                                fileListViewModel.triggerScan()
                                screen = Screen.Reader(file.absolutePath)
                            },
                            onFinished = { _ ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "remove_blank_pages"
                                ) {
                                    screen = Screen.Tools
                                }
                            }
                        )
                    }
                    is Screen.EditBookmarks -> {
                        EditBookmarksScreen(
                            onBack = { screen = Screen.Tools },
                            onOpenResult = { file ->
                                fileListViewModel.triggerScan()
                                screen = Screen.Reader(file.absolutePath)
                            },
                            onFinished = { _ ->
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "edit_bookmarks"
                                ) {
                                    screen = Screen.Tools
                                }
                            }
                        )
                    }
                    is Screen.DevTools -> {
                        DevToolsHomeScreen(
                            onBack = { screen = Screen.Tools },
                            onOpenTool = { screen = Screen.DevTool(it) }
                        )
                    }
                    is Screen.DevTool -> {
                        // Each tool screen owns its BackHandler (innermost wins), so system back
                        // and the toolbar arrow both reach onLeave exactly once.
                        val onLeave: (Boolean) -> Unit = { used ->
                            if (used) {
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "devtool_${current.id.name.lowercase()}"
                                ) {
                                    screen = Screen.DevTools
                                }
                            } else {
                                screen = Screen.DevTools
                            }
                        }
                        when (current.id) {
                            DevToolId.JSON -> JsonToolScreen(onLeave)
                            DevToolId.BASE64 -> Base64ToolScreen(onLeave)
                            DevToolId.HASH -> HashToolScreen(onLeave)
                            DevToolId.URL -> UrlToolScreen(onLeave)
                            DevToolId.UUID -> UuidToolScreen(onLeave)
                            DevToolId.REGEX -> RegexToolScreen(onLeave)
                            DevToolId.DIFF -> DiffToolScreen(onLeave)
                            DevToolId.JWT -> JwtToolScreen(onLeave)
                            DevToolId.TIMESTAMP -> TimestampToolScreen(onLeave)
                            DevToolId.TEXT_CASE -> TextCaseToolScreen(onLeave)
                        }
                    }
                    is Screen.Reader -> {
                        PDFReaderScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.Editor(current.path) },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall },
                            openForms = current.openForms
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
                            onBack = { 
                                fileListViewModel.triggerScan()
                                screen = Screen.FileList 
                            },
                            onSaveSuccess = {
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "editor_save"
                                ) {
                                    screen = Screen.FileList
                                }
                            },
                            isPremium = isPremium,
                            onUpgrade = { screen = Screen.Paywall },
                            onOpenReader = { screen = Screen.Reader(current.path) },
                            startImagePlacement = current.startImagePlacement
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
                            onPdfCreated = { 
                                fileListViewModel.triggerScan()
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "merge_split"
                                ) {
                                    screen = Screen.FileList
                                }
                            },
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
                                InterstitialAdManager.showPostActionAd(
                                    activity = this@MainActivity,
                                    isPremium = isPremium,
                                    actionName = "scan_created"
                                ) {
                                    screen = Screen.FileList
                                }
                            },
                            onChatWithAi = { path, _ ->
                                fileListViewModel.triggerScan()
                                screen = Screen.AiAssistant(path)
                            }
                        )
                    }
                    is Screen.AiAssistant -> {
                        AiDocumentAssistantScreen(
                            documentPath = current.path,
                            onBack = { screen = Screen.FileList }
                        )
                    }
                    is Screen.Settings -> {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onUpgrade = { screen = Screen.Paywall },
                            onOpenTrash = { checkBiometricAndNavigate(Screen.TrashBin) { screen = it } },
                            onOpenLanguage = { screen = Screen.Language },
                            onOpenPrivacyChoices = { ConsentManager.showPrivacyOptionsForm(this@MainActivity) },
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
                    is Screen.Paywall -> {
                        val yearlyPricing = planPricing(playPrices, PremiumRepository.SUB_YEARLY, PremiumRepository.SUB_YEARLY_DISCOUNTED, isEligibleForDiscount, monthlyRegular = playPrices[PremiumRepository.SUB_MONTHLY])
                        val monthlyPricing = planPricing(playPrices, PremiumRepository.SUB_MONTHLY, PremiumRepository.SUB_MONTHLY_DISCOUNTED, isEligibleForDiscount, monthlyRegular = null)
                        PaywallScreen(
                            onBack = { screen = Screen.FileList },
                            // Buy exactly the product whose price is on screen.
                            onSubscribeMonthly = { billingManager.launchPurchase(this@MainActivity, monthlyPricing.productId) },
                            onSubscribeYearly = { billingManager.launchPurchase(this@MainActivity, yearlyPricing.productId) },
                            onStartTrial = {
                                lifecycleScope.launch {
                                    premiumRepository.startTrial()
                                    trialStarted = true
                                    screen = Screen.FileList
                                }
                            },
                            onRestore = { billingManager.restorePurchases() },
                            trialAlreadyStarted = trialStarted,
                            yearly = yearlyPricing,
                            monthly = monthlyPricing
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
    /**
     * What the paywall may show for one plan, built strictly from Google Play product details.
     * The introductory product is used only when Play returns it in the same currency and
     * billing period as the regular plan and it is genuinely cheaper; otherwise the regular
     * plan (and its real price) is shown and bought.
     */
    private fun planPricing(
        prices: Map<String, BillingManager.PlanPrice>,
        regularId: String,
        introId: String,
        eligibleForIntro: Boolean,
        monthlyRegular: BillingManager.PlanPrice?
    ): com.pdfallrounder.app.presentation.ui.paywall.PlanPricing {
        val regular = prices[regularId]
        val intro = if (eligibleForIntro) prices[introId] else null
        val comparable = intro != null && regular != null && intro.currency == regular.currency && intro.period == regular.period
        val pct = com.pdfallrounder.app.presentation.ui.paywall.PlanPricing.percent(intro?.micros, regular?.micros, comparable)
        if (intro != null && pct != null) {
            return com.pdfallrounder.app.presentation.ui.paywall.PlanPricing(introId, intro.formatted, regular?.formatted, pct)
        }
        val savings = if (regular != null && monthlyRegular != null && regular.currency == monthlyRegular.currency &&
            regular.period == "P1Y" && monthlyRegular.period == "P1M"
        ) com.pdfallrounder.app.presentation.ui.paywall.PlanPricing.percent(regular.micros, monthlyRegular.micros * 12, true) else null
        return com.pdfallrounder.app.presentation.ui.paywall.PlanPricing(regularId, regular?.formatted, savingsVsMonthly = savings)
    }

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
            // Use helper with fallback (per-app -> global intent)
            storagePermissionLauncher.launch(
                StoragePermissionHelper.createPermissionIntent(this)
            )
        } else {
            readStoragePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
