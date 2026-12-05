package com.pdfallrounder.app.presentation.ui.settings

import com.pdfallrounder.app.R

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.presentation.ConsentManager
import com.pdfallrounder.app.presentation.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onUpgrade: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onShareApp: () -> Unit,
    onRateApp: () -> Unit,
    onDeleteData: () -> Unit = {},
    onOpenPrivacyChoices: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    // Shown only where the consent law requires a way to change ad consent later.
    val showPrivacyChoices by ConsentManager.privacyOptionsRequiredFlow.collectAsState()
    var showLicenses by remember { mutableStateOf(false) }
    if (showLicenses) OpenSourceLicensesDialog(onDismiss = { showLicenses = false })

    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val securityQuestionEnabled by viewModel.securityQuestionEnabled.collectAsState()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
        ) {
            // ── Premium Banner ──
            PremiumBanner(onUpgrade = onUpgrade)

            Spacer(Modifier.height(8.dp))

            // ── Main Settings Group 1 ──
            SettingsGroup {
                SettingsItem(Icons.Default.Folder, stringResource(R.string.file_manager), onClick = {})
                SettingsItem(Icons.Default.Delete, stringResource(R.string.recycle_bin), onClick = onOpenTrash)
                SettingsSwitchItem(Icons.Default.StayCurrentPortrait, stringResource(R.string.keep_screen_on), keepScreenOn, onCheckedChange = { viewModel.setKeepScreenOn(it) })
                SettingsItem(Icons.Default.DocumentScanner, stringResource(R.string.scan_settings), onClick = {})
                SettingsItem(Icons.Default.Share, stringResource(R.string.share_app), onClick = onShareApp)
            }

            // ── Main Settings Group 2: Security ──
            SettingsGroup {
                SettingsSwitchItem(
                    Icons.Default.Lock,
                    stringResource(R.string.app_lock),
                    appLockEnabled,
                    stringResource(R.string.app_lock_hint),
                    onCheckedChange = { viewModel.setAppLockEnabled(it) }
                )
                if (appLockEnabled) {
                    SettingsItem(
                        Icons.Default.Pin,
                        stringResource(R.string.manage_pin),
                        subtitle = if (viewModel.isPinSet()) stringResource(R.string.pin_set) else stringResource(R.string.pin_not_set),
                        onClick = { /* PIN setup is handled by the lock screen itself */ }
                    )
                }
                SettingsSwitchItem(Icons.Default.Fingerprint, stringResource(R.string.biometric_lock), biometricLockEnabled, stringResource(R.string.biometric_lock_hint), onCheckedChange = { viewModel.setBiometricLockEnabled(it) })
                SettingsSwitchItem(Icons.Default.Shield, stringResource(R.string.security_question), securityQuestionEnabled, stringResource(R.string.security_question_hint), onCheckedChange = { viewModel.setSecurityQuestionEnabled(it) })
                SettingsSelectorItem(Icons.Default.Palette, stringResource(R.string.theme), themeMode.name.lowercase().replaceFirstChar { it.uppercase() }, onClick = {})
                SettingsSelectorItem(Icons.Default.Language, stringResource(R.string.language_options), java.util.Locale.getDefault().displayLanguage.replaceFirstChar { it.uppercase() }, onClick = onOpenLanguage)
                SettingsSelectorItem(Icons.AutoMirrored.Filled.ChromeReaderMode, stringResource(R.string.default_reader), "", onClick = {})
                SettingsSwitchItem(Icons.Default.Notifications, stringResource(R.string.notifications), notificationsEnabled, onCheckedChange = { viewModel.setNotificationsEnabled(it) })
            }

            // ── Support & Info Group ──
            SettingsGroup {
                SettingsItem(Icons.AutoMirrored.Filled.Send, stringResource(R.string.join_telegram), onClick = {})
                SettingsItem(Icons.Default.EditNote, stringResource(R.string.request_features), onClick = {})
                SettingsItem(Icons.AutoMirrored.Filled.Help, stringResource(R.string.faq), onClick = {})
                SettingsItem(Icons.Default.Star, stringResource(R.string.rate_us), onClick = onRateApp)
                SettingsItem(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.feedback), onClick = {})
                SettingsItem(Icons.Default.RocketLaunch, stringResource(R.string.new_version), showNewBadge = true, onClick = {})
                SettingsItem(Icons.Default.Shield, stringResource(R.string.privacy_policy), onClick = onOpenPrivacy)
                SettingsItem(Icons.AutoMirrored.Filled.Notes, stringResource(R.string.terms_of_use), onClick = onOpenTerms)
                SettingsItem(Icons.Default.Info, stringResource(R.string.open_source_licenses), onClick = { showLicenses = true })
            }

            // ── Privacy & Data Group (Google Play compliance) ──
            SettingsGroup {
                if (showPrivacyChoices) {
                    SettingsItem(
                        Icons.Default.PrivacyTip,
                        stringResource(R.string.privacy_choices),
                        subtitle = stringResource(R.string.privacy_choices_hint),
                        onClick = onOpenPrivacyChoices
                    )
                }
                SettingsItem(
                    Icons.Default.DeleteForever,
                    stringResource(R.string.delete_my_data),
                    subtitle = stringResource(R.string.delete_my_data_hint),
                    onClick = { onDeleteData() }
                )
                SettingsItem(
                    Icons.Default.Description,
                    stringResource(R.string.data_safety_info),
                    subtitle = stringResource(R.string.data_safety_info_hint),
                    onClick = onOpenPrivacy
                )
            }

            // ── Version Info ──
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.version_fmt, uiState.appVersion),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
fun PremiumBanner(onUpgrade: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFFFDD835), Color(0xFFFFB300))
                    )
                )
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(stringResource(R.string.unlock_premium), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color(0xFF5D4037))
                Text(stringResource(R.string.remove_all_ads), fontSize = 12.sp, color = Color(0xFF5D4037).copy(alpha = 0.8f))
            }
            Button(
                onClick = onUpgrade,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text(stringResource(R.string.go), color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(content = content)
    }
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    showNewBadge: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, color = Color.Gray)
            }
        }
        if (showNewBadge) {
            Surface(
                color = Color.Red,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text(stringResource(R.string.new_badge), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

@Composable
fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, color = Color.Gray)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.Red, checkedTrackColor = Color.Red.copy(alpha = 0.3f))
        )
    }
}

@Composable
fun SettingsSelectorItem(
    icon: ImageVector,
    title: String,
    selectedValue: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Text(title, modifier = Modifier.weight(1f), fontSize = 15.sp)
        Text(selectedValue, fontSize = 14.sp, color = Color.Gray)
        Icon(Icons.Default.ArrowDropDown, null, tint = Color.Gray)
    }
}
