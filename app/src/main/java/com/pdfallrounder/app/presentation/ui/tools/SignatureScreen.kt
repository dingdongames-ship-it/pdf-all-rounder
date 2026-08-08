package com.pdfallrounder.app.presentation.ui.tools

import com.pdfallrounder.app.R

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.pdfallrounder.app.presentation.haptics.HapticConfirmation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureScreen(
    onBack: () -> Unit,
    onSignatureSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val hapticConfirmation = remember { HapticConfirmation(haptic) }
    val points = remember { mutableStateListOf<Pair<Float, Float>>() }
    var hasDrawn by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.standalone_signature), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        points.clear()
                        hasDrawn = false
                    }) {
                        Icon(Icons.Default.Clear, stringResource(R.string.clear))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.sign_name_hint),
                style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.ui.graphics.Color.Gray
            )

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(androidx.compose.ui.graphics.Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                points.add(Pair(offset.x, offset.y))
                                hasDrawn = true
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                points.add(Pair(change.position.x, change.position.y))
                            }
                        )
                    }
            ) {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    if (points.size > 1) {
                        val path = Path().apply {
                            points.forEachIndexed { i, (x, y) ->
                                if (i == 0) moveTo(x, y) else lineTo(x, y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = androidx.compose.ui.graphics.Color.Black,
                            style = Stroke(
                                width = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
                
                if (!hasDrawn) {
                    Text(
                        stringResource(R.string.sign_here),
                        modifier = Modifier.align(Alignment.Center),
                        color = androidx.compose.ui.graphics.Color.LightGray,
                        style = MaterialTheme.typography.headlineLarge
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    hapticConfirmation.begin()
                    val signaturePath = saveSignatureToCache(context, points)
                    if (signaturePath != null) {
                        hapticConfirmation.emitOnSuccess(true)
                        onSignatureSaved(signaturePath)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = hasDrawn,
                shape = RoundedCornerShape(28.dp)
            ) {
                Icon(Icons.Default.Check, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.save_signature))
            }
        }
    }
}

private fun saveSignatureToCache(context: android.content.Context, points: List<Pair<Float, Float>>): String? {
    if (points.isEmpty()) return null
    try {
        // Create a bitmap with enough space
        val minX = points.minOf { it.first }
        val maxX = points.maxOf { it.first }
        val minY = points.minOf { it.second }
        val maxY = points.maxOf { it.second }
        
        val width = (maxX - minX + 100).toInt().coerceAtLeast(100)
        val height = (maxY - minY + 100).toInt().coerceAtLeast(100)
        
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 10f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }
        
        val path = android.graphics.Path()
        points.forEachIndexed { i, (x, y) ->
            val relX = x - minX + 50
            val relY = y - minY + 50
            if (i == 0) path.moveTo(relX, relY) else path.lineTo(relX, relY)
        }
        canvas.drawPath(path, paint)
        
        val file = File(context.cacheDir, "signature_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file.absolutePath
    } catch (e: Exception) {
        return null
    }
}
