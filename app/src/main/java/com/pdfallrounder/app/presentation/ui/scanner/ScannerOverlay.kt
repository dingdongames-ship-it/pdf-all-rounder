package com.pdfallrounder.app.presentation.ui.scanner

import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun ScannerOverlay(
    corners: List<PointF>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (corners.size == 4) {
            val path = Path().apply {
                moveTo(corners[0].x, corners[0].y)
                lineTo(corners[1].x, corners[1].y)
                lineTo(corners[2].x, corners[2].y)
                lineTo(corners[3].x, corners[3].y)
                close()
            }
            
            // Draw document outline
            drawPath(
                path = path,
                color = Color(0xFF4CAF50),
                style = Stroke(width = 3.dp.toPx())
            )
            
            // Draw corner points
            corners.forEach { point ->
                drawCircle(
                    color = Color.White,
                    radius = 6.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(point.x, point.y)
                )
                drawCircle(
                    color = Color(0xFF4CAF50),
                    radius = 4.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(point.x, point.y)
                )
            }
        }
    }
}
