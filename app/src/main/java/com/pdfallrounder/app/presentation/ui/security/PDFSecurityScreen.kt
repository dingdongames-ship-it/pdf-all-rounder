package com.pdfallrounder.app.presentation.ui.security

import com.pdfallrounder.app.R

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.presentation.viewmodel.SecurityViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SecurityMode { LOCK, UNLOCK }

/** Password strength levels. */
private enum class PasswordStrength(val labelRes: Int, val color: androidx.compose.ui.graphics.Color, val fraction: Float) {
    NONE(R.string.none, androidx.compose.ui.graphics.Color.Gray, 0f),
    WEAK(R.string.strength_weak, androidx.compose.ui.graphics.Color(0xFFF44336), 0.25f),
    FAIR(R.string.strength_fair, androidx.compose.ui.graphics.Color(0xFFFF9800), 0.5f),
    STRONG(R.string.strength_strong, androidx.compose.ui.graphics.Color(0xFF8BC34A), 0.75f),
    VERY_STRONG(R.string.strength_very_strong, androidx.compose.ui.graphics.Color(0xFF4CAF50), 1f);
}

/** Estimate password strength based on common heuristics. */
private fun evaluatePasswordStrength(pw: String): PasswordStrength {
    if (pw.isEmpty()) return PasswordStrength.NONE
    var score = 0
    if (pw.length >= 8) score++
    if (pw.length >= 12) score++
    if (pw.length >= 16) score++
    if (pw.any { it.isLowerCase() } && pw.any { it.isUpperCase() }) score++
    if (pw.any { it.isDigit() }) score++
    if (pw.any { !it.isLetterOrDigit() }) score++
    return when {
        score <= 2 -> PasswordStrength.WEAK
        score == 3 -> PasswordStrength.FAIR
        score == 4 -> PasswordStrength.STRONG
        else -> PasswordStrength.VERY_STRONG
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PDFSecurityScreen(
    mode: SecurityMode,
    onBack: () -> Unit,
    onPdfProcessed: (String) -> Unit,
    viewModel: SecurityViewModel = viewModel()
) {
    val context = LocalContext.current
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    
    val isProcessing by viewModel.isProcessing.collectAsState()
    val resultPath by viewModel.resultPath.collectAsState()
    val error by viewModel.error.collectAsState()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> selectedUri = uri }

    LaunchedEffect(resultPath) {
        resultPath?.let {
            onPdfProcessed(it)
            viewModel.reset()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (mode == SecurityMode.LOCK) stringResource(R.string.lock_pdf) else stringResource(R.string.unlock_pdf), fontWeight = FontWeight.Bold) },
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // File selection
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                onClick = { launcher.launch("application/pdf") }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selectedUri == null) Icons.Default.PictureAsPdf else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (selectedUri == null) Color.Gray else Color(0xFF4CAF50)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (selectedUri == null) stringResource(R.string.select_pdf_file) else stringResource(R.string.file_selected),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Password entry
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (mode == SecurityMode.LOCK) stringResource(R.string.set_password) else stringResource(R.string.enter_password)) },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                enabled = !isProcessing
            )

            // Password strength meter (only when setting a password)
            if (mode == SecurityMode.LOCK && password.isNotEmpty()) {
                val strength = evaluatePasswordStrength(password)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.password_strength),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(strength.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = strength.color
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { strength.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = strength.color,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                if (password.length < 8) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_too_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (error != null) {
                Surface(
                    modifier = Modifier.padding(top = 16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (isProcessing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    color = if (mode == SecurityMode.LOCK) Color(0xFF00BCD4) else Color(0xFF8BC34A)
                )
            }

            val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

            Button(
                onClick = {
                    selectedUri?.let { uri ->
                        // Copy content:// URI to a temp file — uri.path is NOT a
                        // valid filesystem path for content URIs.
                        coroutineScope.launch {
                            val inputPath = withContext(Dispatchers.IO) {
                                val tmpFile = File(context.cacheDir, "input_${System.currentTimeMillis()}.pdf")
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    tmpFile.outputStream().use { output ->
                                        input.copyTo(output)
                                    }
                                }
                                if (tmpFile.exists() && tmpFile.length() > 0) tmpFile.absolutePath else null
                            } ?: return@launch
                            val out = File(context.cacheDir, "secured_${System.currentTimeMillis()}.pdf").absolutePath
                            if (mode == SecurityMode.LOCK) {
                                viewModel.lockPdf(inputPath, password, out)
                            } else {
                                viewModel.unlockPdf(inputPath, password, out)
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = selectedUri != null && password.isNotBlank() && !isProcessing,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == SecurityMode.LOCK) Color(0xFF00BCD4) else Color(0xFF8BC34A)
                )
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    Text(if (mode == SecurityMode.LOCK) stringResource(R.string.lock_pdf) else stringResource(R.string.unlock_pdf), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
