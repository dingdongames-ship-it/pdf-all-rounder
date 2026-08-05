package com.pdfallrounder.app.presentation.ui.settings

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.presentation.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onUpgrade: () -> Unit
) {
    val scrollState = rememberScrollState()
    
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val securityQuestionEnabled by viewModel.securityQuestionEnabled.collectAsState()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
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
                SettingsItem(Icons.Default.Folder, "File manager", onClick = {})
                SettingsItem(Icons.Default.Delete, "Recycle bin", onClick = {})
                SettingsSwitchItem(Icons.Default.StayCurrentPortrait, "Keep screen on", keepScreenOn, onCheckedChange = { viewModel.setKeepScreenOn(it) })
                SettingsItem(Icons.Default.DocumentScanner, "Scan settings", onClick = {})
                SettingsItem(Icons.Default.Share, "Share app", onClick = {})
            }

            // ── Main Settings Group 2 ──
            SettingsGroup {
                SettingsSwitchItem(Icons.Default.Fingerprint, "Biometric lock", biometricLockEnabled, "Require fingerprint for locked files", onCheckedChange = { viewModel.setBiometricLockEnabled(it) })
                SettingsSwitchItem(Icons.Default.Lock, "Security question", securityQuestionEnabled, "Help reset your password", onCheckedChange = { viewModel.setSecurityQuestionEnabled(it) })
                SettingsSelectorItem(Icons.Default.Palette, "Theme", themeMode.name.lowercase().replaceFirstChar { it.uppercase() }, onClick = {})
                SettingsSelectorItem(Icons.Default.Language, "Language options", "English", onClick = {})
                SettingsSelectorItem(Icons.AutoMirrored.Filled.ChromeReaderMode, "Default reader", "", onClick = {})
                SettingsSwitchItem(Icons.Default.Notifications, "Notifications", notificationsEnabled, onCheckedChange = { viewModel.setNotificationsEnabled(it) })
            }

            // ── Support & Info Group ──
            SettingsGroup {
                SettingsItem(Icons.AutoMirrored.Filled.Send, "Join us on Telegram", onClick = {})
                SettingsItem(Icons.Default.EditNote, "Request more features", onClick = {})
                SettingsItem(Icons.AutoMirrored.Filled.Help, "FAQ", onClick = {})
                SettingsItem(Icons.Default.Star, "Rate us", onClick = {})
                SettingsItem(Icons.AutoMirrored.Filled.Chat, "Feedback or suggestion", onClick = {})
                SettingsItem(Icons.Default.RocketLaunch, "New version detected", showNewBadge = true, onClick = {})
                SettingsItem(Icons.Default.Shield, "Privacy Policy", onClick = {})
                SettingsItem(Icons.AutoMirrored.Filled.Notes, "Terms of Use", onClick = {})
            }

            // ── Version Info ──
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Version: ${uiState.appVersion}",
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
                Text("Unlock Premium", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color(0xFF5D4037))
                Text("Remove all ads", fontSize = 12.sp, color = Color(0xFF5D4037).copy(alpha = 0.8f))
            }
            Button(
                onClick = onUpgrade,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Go", color = Color.Black, fontWeight = FontWeight.Bold)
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
        Text(title, modifier = Modifier.weight(1f), fontSize = 15.sp)
        if (showNewBadge) {
            Surface(
                color = Color.Red,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text("NEW", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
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
