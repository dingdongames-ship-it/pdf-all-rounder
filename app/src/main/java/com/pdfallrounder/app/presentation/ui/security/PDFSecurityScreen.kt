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
import java.io.File

enum class SecurityMode { LOCK, UNLOCK }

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
                shape = RoundedCornerShape(12.dp)
            )

            if (error != null) {
                Text(
                    text = error!!,
                    color = Color.Red,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    selectedUri?.let { uri ->
                        // Simple Uri to Path (Note: use actual path extraction in real app)
                        val inputPath = uri.path ?: return@let
                        val out = File(context.cacheDir, "secured_${System.currentTimeMillis()}.pdf").absolutePath
                        if (mode == SecurityMode.LOCK) {
                            viewModel.lockPdf(inputPath, password, out)
                        } else {
                            viewModel.unlockPdf(inputPath, password, out)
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
