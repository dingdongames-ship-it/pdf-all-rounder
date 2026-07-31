package com.pdfallrounder.app.presentation

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.data.local.preferences.ThemeMode
import com.pdfallrounder.app.data.local.preferences.ThemePreferences
import com.pdfallrounder.app.presentation.ui.editor.PDFEditorScreen
import com.pdfallrounder.app.presentation.ui.merge.MergeSplitScreen
import com.pdfallrounder.app.presentation.ui.pagemanager.PageManagerScreen
import com.pdfallrounder.app.presentation.ui.trash.TrashBinScreen
import com.pdfallrounder.app.presentation.ui.reader.PDFReaderScreen
import com.pdfallrounder.app.presentation.ui.reader.ReaderScreen
import com.pdfallrounder.app.presentation.ui.scanner.PDFScannerScreen
import com.pdfallrounder.app.presentation.ui.settings.SettingsScreen
import com.pdfallrounder.app.presentation.viewmodel.FileListViewModel
import com.pdfallrounder.app.presentation.viewmodel.SettingsViewModel

/** Navigation destinations. */
private sealed class Screen {
    data object FileList : Screen()
    data class Reader(val path: String) : Screen()
    data class Editor(val path: String) : Screen()
    data class PageManager(val path: String) : Screen()
    data object Scanner : Screen()
    data object MergeSplit : Screen()
    data object TrashBin : Screen()
    data object Settings : Screen()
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

/** AMOLED pure-black scheme — true #000 background for OLED power savings. */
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

class MainActivity : ComponentActivity() {

    private val fileListViewModel: FileListViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()
    private val themePreferences by lazy { ThemePreferences(this) }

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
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
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val permissionGranted by fileListViewModel.storagePermissionGranted.collectAsState()
                    val documents by fileListViewModel.documents.collectAsState()
                    val isScanning by fileListViewModel.isScanning.collectAsState()

                    val favorites by fileListViewModel.favorites.collectAsState()
                    val favoriteCount by fileListViewModel.favoriteCount.collectAsState()

                    var screen by remember { mutableStateOf<Screen>(Screen.FileList) }

                    LaunchedEffect(permissionGranted) {
                        if (!permissionGranted) {
                            requestStoragePermission()
                        }
                    }

                    when (val current = screen) {
                        is Screen.FileList -> {
                            ReaderScreen(
                                documents = documents,
                                isScanning = isScanning,
                                onOpenDocument = { doc ->
                                    fileListViewModel.markOpened(doc)
                                    screen = Screen.Editor(doc.path)
                                },
                                onRefresh = { fileListViewModel.triggerScan() },
                                onSearchQuery = { fileListViewModel.setSearchQuery(it) },
                                onOpenScanner = { screen = Screen.Scanner },
                                onOpenSettings = { screen = Screen.Settings },
                                onOpenMergeSplit = { screen = Screen.MergeSplit },
                                onOpenTrash = { screen = Screen.TrashBin },
                                onDeleteDocument = { doc -> fileListViewModel.moveToTrash(doc) },
                                onOpenPageManager = { doc -> screen = Screen.PageManager(doc.path) },
                                onToggleFavorite = { doc -> fileListViewModel.toggleFavorite(doc) },
                                favoriteCount = favoriteCount
                            )
                        }
                    is Screen.Reader -> {
                        PDFReaderScreen(
                                documentPath = current.path,
                                onBack = { screen = Screen.FileList }
                            )
                        }
                        is Screen.Editor -> {
                            PDFEditorScreen(
                                documentPath = current.path,
                                onBack = { screen = Screen.FileList }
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
                                onBack = { screen = Screen.FileList }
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
                                onBack = {
                                    fileListViewModel.onPermissionResult(
                                        Environment.isExternalStorageManager()
                                    )
                                    screen = Screen.FileList
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${packageName}")
            )
            storagePermissionLauncher.launch(intent)
        }
    }
}
