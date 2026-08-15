package com.pdfallrounder.app.presentation.ui.splash

import com.pdfallrounder.app.R
import com.pdfallrounder.app.PDFAllRounderApp

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0f) }
    
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1.2f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
        // Skip the hold time under Robolectric, where the paused main looper
        // never lets delay() elapse and the app would be stuck on the splash.
        if (!PDFAllRounderApp.isRobolectric) {
            delay(1500)
        }
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.PictureAsPdf,
                contentDescription = null,
                tint = Color(0xFFDD202A),
                modifier = Modifier.size(80.dp).scale(scale.value)
            )
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.all_pdf_reader),
                color = Color.Black,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(Modifier.height(100.dp))
        }
        
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.may_contain_ads),
                color = Color.Gray,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            LinearProgressIndicator(
                modifier = Modifier
                    .width(180.dp)
                    .height(3.dp)
                    .clip(CircleShape),
                color = Color(0xFFDD202A),
                trackColor = Color(0xFFEEEEEE)
            )
        }
    }
}
