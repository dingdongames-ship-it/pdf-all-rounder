package com.pdfallrounder.app.presentation.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.repository.DocumentRepositoryImpl
import com.pdfallrounder.app.presentation.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class RecentPdfWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { WidgetContent() }
    }
}

@Composable
private fun WidgetContent() {
    val context = LocalContext.current
    val docs = runCatching {
        val repo = DocumentRepositoryImpl(
            PDFAllRounderApp.instance.database.pdfDao()
        )
        runBlocking { repo.allDocumentsFlow.first().take(5) }
    }.getOrElse { emptyList() }

    GlanceTheme {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(12.dp)
                .background(ColorProvider(day = ComposeColor.White, night = ComposeColor(0xFF1E1E1E)))
        ) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Text(
                    text = "Recent PDFs",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ColorProvider(day = ComposeColor(0xFFDD202A), night = ComposeColor(0xFFFF6B70))
                    ),
                    modifier = GlanceModifier.padding(bottom = 8.dp)
                )

                if (docs.isEmpty()) {
                    Text(
                        text = "Open a PDF to see it here",
                        style = TextStyle(fontSize = 12.sp),
                        modifier = GlanceModifier.padding(top = 16.dp)
                    )
                } else {
                    for (doc in docs) {
                        val intent = Intent(context, MainActivity::class.java).apply {
                            action = Intent.ACTION_VIEW
                            putExtra("OPEN_PDF_PATH", doc.path)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "📄",
                                modifier = GlanceModifier.padding(end = 8.dp)
                            )
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                Text(
                                    text = doc.fileName,
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1
                                )
                                Text(
                                    text = formatWidgetSize(doc.fileSizeBytes),
                                    style = TextStyle(fontSize = 10.sp, color = ColorProvider(day = ComposeColor.Gray, night = ComposeColor.LightGray))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatWidgetSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
