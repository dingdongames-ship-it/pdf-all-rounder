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
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var currentStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val hasDrawn = strokes.isNotEmpty() || currentStroke.isNotEmpty()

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
                    if (strokes.isNotEmpty()) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            strokes.removeAt(strokes.lastIndex)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.undo))
                        }
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        strokes.clear()
                        currentStroke = emptyList()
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
                                currentStroke = listOf(Pair(offset.x, offset.y))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                currentStroke = currentStroke + Pair(change.position.x, change.position.y)
                            },
                            onDragEnd = {
                                if (currentStroke.isNotEmpty()) {
                                    strokes.add(currentStroke)
                                    currentStroke = emptyList()
                                }
                            },
                            onDragCancel = {
                                currentStroke = emptyList()
                            }
                        )
                    }
            ) {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
                    for (stroke in allStrokes) {
                        if (stroke.size > 1) {
                            val path = Path().apply {
                                stroke.forEachIndexed { i, (x, y) ->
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
                        } else if (stroke.size == 1) {
                            drawCircle(
                                color = androidx.compose.ui.graphics.Color.Black,
                                radius = 2.dp.toPx(),
                                center = androidx.compose.ui.geometry.Offset(stroke[0].first, stroke[0].second)
                            )
                        }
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
                    val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
                    val signaturePath = saveSignatureToCache(context, allStrokes)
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

private fun saveSignatureToCache(context: android.content.Context, allStrokes: List<List<Pair<Float, Float>>>): String? {
    val flatPoints = allStrokes.flatten()
    if (flatPoints.isEmpty()) return null
    var bitmap: Bitmap? = null
    try {
        // Create a bitmap with enough space
        val minX = flatPoints.minOf { it.first }
        val maxX = flatPoints.maxOf { it.first }
        val minY = flatPoints.minOf { it.second }
        val maxY = flatPoints.maxOf { it.second }
        
        val width = (maxX - minX + 100).toInt().coerceAtLeast(100)
        val height = (maxY - minY + 100).toInt().coerceAtLeast(100)
        
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 10f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }
        
        for (stroke in allStrokes) {
            if (stroke.size > 1) {
                val path = android.graphics.Path()
                stroke.forEachIndexed { i, (x, y) ->
                    val relX = x - minX + 50
                    val relY = y - minY + 50
                    if (i == 0) path.moveTo(relX, relY) else path.lineTo(relX, relY)
                }
                canvas.drawPath(path, paint)
            } else if (stroke.size == 1) {
                val relX = stroke[0].first - minX + 50
                val relY = stroke[0].second - minY + 50
                canvas.drawCircle(relX, relY, 5f, paint)
            }
        }
        
        val file = File(context.cacheDir, "signature_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file.absolutePath
    } catch (e: Exception) {
        return null
    } finally {
        if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
    }
}
