package com.pdfallrounder.app.presentation.ui.components

import com.pdfallrounder.app.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun NewVersionPopup(
    versionName: String,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White
        ) {
            Box {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                ) {
                    Icon(Icons.Default.Close, null, tint = Color.Gray)
                }

                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Rocket Header mimicking screenshot
                    Box(modifier = Modifier.height(180.dp), contentAlignment = Alignment.Center) {
                        Surface(
                            modifier = Modifier.size(120.dp).offset(y = (-20).dp),
                            shape = CircleShape,
                            color = Color(0xFFE3F2FD)
                        ) {
                            Icon(
                                Icons.Default.RocketLaunch,
                                null,
                                modifier = Modifier.size(60.dp).padding(24.dp),
                                tint = Color(0xFF2196F3)
                            )
                        }
                        
                        Text(
                            text = stringResource(R.string.new_version),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    Surface(
                        color = Color(0xFFDD202A),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = versionName,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    Text(
                        stringResource(R.string.update_satisfaction),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )

                    Spacer(Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UpdateFeatureItem(stringResource(R.string.update_feature_reading))
                        UpdateFeatureItem(stringResource(R.string.update_feature_performance))
                        UpdateFeatureItem(stringResource(R.string.update_feature_bugfixes))
                    }

                    Spacer(Modifier.height(32.dp))

                    Button(
                        onClick = onUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDD202A)),
                        shape = RoundedCornerShape(28.dp)
                    ) {
                        Text(stringResource(R.string.update), fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateFeatureItem(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Close, // Using Check icon placeholder
            null,
            tint = Color(0xFFDD202A),
            modifier = Modifier.size(16.dp).background(Color(0xFFDD202A).copy(alpha = 0.1f), CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
