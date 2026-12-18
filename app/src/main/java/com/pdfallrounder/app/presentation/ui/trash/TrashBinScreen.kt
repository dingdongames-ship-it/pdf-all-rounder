package com.pdfallrounder.app.presentation.ui.trash

import com.pdfallrounder.app.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
// mutableStateSetOf removed — using mutableStateOf(setOf()) instead
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.data.local.db.TrashEntity
import com.pdfallrounder.app.data.local.preferences.ThemePreferences
import com.pdfallrounder.app.presentation.security.BiometricHelper
import com.pdfallrounder.app.presentation.viewmodel.TrashBinViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashBinScreen(
    onBack: () -> Unit,
    onRestored: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrashBinViewModel = viewModel()
) {
    val trashItems by viewModel.trashItems.collectAsState()
    val count by viewModel.trashCount.collectAsState()
    var confirmDeleteId by remember { mutableStateOf<Long?>(null) }
    var confirmBulkDelete by remember { mutableStateOf(false) }

    // Multi-select state
    val selectedIds = remember { mutableStateOf(setOf<Long>()) }
    val selectionMode = selectedIds.value.isNotEmpty()

    // Biometric gate — restore requires fingerprint/face when the user enabled it
    val context = LocalContext.current
    val themePreferences = remember { ThemePreferences(context) }
    val biometricEnabled by themePreferences.biometricLockEnabledFlow.collectAsState(initial = false)

    fun authenticateThenBulkRestore() {
        val itemsToRestore = trashItems.filter { it.id in selectedIds.value }
        if (biometricEnabled && BiometricHelper.isAvailable(context)) {
            val activity = context as? FragmentActivity
            if (activity != null) {
                BiometricHelper.authenticate(
                    activity = activity,
                    title = context.getString(R.string.restore_document),
                    subtitle = context.getString(R.string.restore_n_documents, itemsToRestore.size),
                    onSuccess = {
                        viewModel.restoreItems(itemsToRestore)
                        selectedIds.value = emptySet()
                    },
                    onFailure = { /* cancelled */ }
                )
            }
        } else {
            viewModel.restoreItems(itemsToRestore)
            selectedIds.value = emptySet()
        }
    }

    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.value.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds.value = emptySet() }) {
                            Icon(Icons.Default.Close, stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (selectedIds.value.size == trashItems.size) selectedIds.value = emptySet()
                            else selectedIds.value = trashItems.map { it.id }.toSet()
                        }) {
                            Icon(
                                if (selectedIds.value.size == trashItems.size) Icons.Default.CheckBox else Icons.Default.SelectAll,
                                stringResource(R.string.select_all_clear)
                            )
                        }
                        IconButton(onClick = { authenticateThenBulkRestore() }) {
                            Icon(Icons.Default.Restore, stringResource(R.string.restore))
                        }
                        IconButton(onClick = { confirmBulkDelete = true }) {
                            Icon(Icons.Default.DeleteForever, stringResource(R.string.delete_permanently), tint = MaterialTheme.colorScheme.error)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.recycle_bin_count, count)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        modifier = modifier
    ) { padding ->
        if (trashItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.padding(16.dp))
                Text(
                    text = stringResource(R.string.recycle_bin_empty),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.deleted_pdfs_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                items(trashItems, key = { it.id }) { item ->
                    TrashItemCard(
                        item = item,
                        isSelected = item.id in selectedIds.value,
                        selectionMode = selectionMode,
                        onToggleSelection = {
                            if (item.id in selectedIds.value) selectedIds.value = selectedIds.value - item.id
                            else selectedIds.value = selectedIds.value + item.id
                        },
                        onRestore = {
                            if (biometricEnabled && BiometricHelper.isAvailable(context)) {
                                val activity = context as? FragmentActivity
                                if (activity != null) {
                                    BiometricHelper.authenticate(
                                        activity = activity,
                                        title = context.getString(R.string.restore_document),
                                        subtitle = context.getString(R.string.authenticate_restore, item.fileName),
                                        onSuccess = { viewModel.restoreItem(item) },
                                        onFailure = { /* cancelled or failed */ }
                                    )
                                }
                            } else {
                                viewModel.restoreItem(item)
                            }
                        },
                        onPermanentDelete = { confirmDeleteId = item.id },
                        onLongClick = {
                            if (!selectionMode) selectedIds.value = selectedIds.value + item.id
                        }
                    )
                }
            }
        }

        // Single-item confirm permanent delete dialog
        confirmDeleteId?.let { id ->
            val item = trashItems.find { it.id == id }
            AlertDialog(
                onDismissRequest = { confirmDeleteId = null },
                title = { Text(stringResource(R.string.delete_permanently_q)) },
                text = {
                    Text(stringResource(R.string.permanent_delete_warning, item?.fileName ?: stringResource(R.string.this_file)))
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.permanentlyDelete(id)
                        confirmDeleteId = null
                    }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteId = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        // Bulk delete confirmation dialog
        if (confirmBulkDelete) {
            AlertDialog(
                onDismissRequest = { confirmBulkDelete = false },
                title = { Text(stringResource(R.string.delete_permanently_q)) },
                text = {
                    Text(stringResource(R.string.bulk_delete_warning, selectedIds.value.size))
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.permanentlyDeleteAll(selectedIds.value.toList())
                        selectedIds.value = emptySet()
                        confirmBulkDelete = false
                    }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmBulkDelete = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrashItemCard(
    item: TrashEntity,
    isSelected: Boolean,
    selectionMode: Boolean,
    onToggleSelection: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = if (isSelected) CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ) else CardDefaults.cardColors()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .let { mod ->
                    if (selectionMode) mod.then(
                        Modifier.clickable { onToggleSelection() }
                    ) else mod
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelection() }
                )
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val dateStr = SimpleDateFormat("MMM dd", Locale.getDefault())
                    .format(Date(item.deletedAt))
                val daysLeft = ((item.expiresAt - System.currentTimeMillis()) / (24 * 60 * 60 * 1000)).toInt()
                Text(
                    text = stringResource(R.string.deleted_days_left, dateStr, daysLeft.coerceAtLeast(0)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!selectionMode) {
                IconButton(onClick = onPermanentDelete) {
                    Icon(
                        Icons.Default.DeleteForever,
                        contentDescription = stringResource(R.string.delete_permanently),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRestore) {
                    Icon(
                        Icons.Default.Restore,
                        contentDescription = stringResource(R.string.restore),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
