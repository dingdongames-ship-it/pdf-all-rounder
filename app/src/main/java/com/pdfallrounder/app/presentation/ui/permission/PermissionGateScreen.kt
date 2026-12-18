package com.pdfallrounder.app.presentation.ui.permission

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Explains why the app asks for storage access before scanning the device for documents.
 *
 * Access is optional: users who decline can still open any file through the system picker
 * ([onPickFile]) or continue to the library, which then lists only the files they open
 * ([onContinueWithoutAccess]). Google Play's All-files-access policy expects the app to stay
 * usable when the permission is refused.
 */
@Composable
fun PermissionGateScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFile: () -> Unit,
    onContinueWithoutAccess: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.FolderOff,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Storage Access Required",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "To list every PDF, Word, Excel and image file on your device in one place, PDF All Rounder needs \"All files access\".\n\n" +
                    "You don't have to allow it: you can open any file yourself with the system file picker instead.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onRequestPermission,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Text("Grant Access")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Open Settings Manually")
        }

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedButton(
            onClick = onPickFile,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Open a file instead")
        }

        Spacer(modifier = Modifier.height(4.dp))

        TextButton(
            onClick = onContinueWithoutAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Continue without access")
        }
    }
}
