package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.EditBookmarksOptions
import com.pdfallrounder.app.data.tools.EditBookmarksTool
import com.pdfallrounder.app.data.tools.OutlineEntry
import com.pdfallrounder.app.data.tools.OutlineTree
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import com.pdfallrounder.app.data.tools.readOutline
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScaffold
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the title/page dialog is doing: adding a new bookmark, renaming one, or changing one's page. */
private sealed interface BookmarkDialog {
    data object Add : BookmarkDialog
    data class Rename(val id: Long) : BookmarkDialog
    data class ChangePage(val id: Long) : BookmarkDialog
}

@Composable
fun EditBookmarksScreen(
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var picked by remember { mutableStateOf<StagedInput?>(null) }
    var needsPassword by remember { mutableStateOf(false) }

    ToolScaffold(
        title = stringResource(R.string.tool_edit_bookmarks),
        state = state,
        onBack = onBack,
        onPickedFile = { uri, name ->
            scope.launch {
                try {
                    val file = ToolInputStager(context).stage(uri, name)
                    needsPassword = withContext(Dispatchers.IO) { PdfPasswordProbe.needsPassword(file) }
                    picked = StagedInput(file, name, null)
                } catch (_: ToolUserException) {
                    // Staging failed; the picker stays up so the user can choose another file.
                }
            }
        },
        onCancel = viewModel::cancel,
        onOpenResult = { /* Task 11 wires opening a result in the viewer. */ },
        onDone = {
            val first = (state as? ToolState.Done)?.result?.outputs?.firstOrNull()
            if (first != null) onFinished(first) else onBack()
        },
        picked = picked,
        needsPassword = needsPassword,
        onPasswordEntered = { password ->
            picked = picked?.copy(password = password)
            needsPassword = false
        },
    ) { input ->
        BookmarksEditor(input, needsPassword) { entries, untitled ->
            viewModel.start(EditBookmarksTool, input, EditBookmarksOptions(entries, untitled))
        }
    }
}

@Composable
private fun BookmarksEditor(
    input: StagedInput,
    waitingForPassword: Boolean,
    onSave: (List<OutlineEntry>, String) -> Unit,
) {
    val context = LocalContext.current
    var entries by remember(input) { mutableStateOf<List<OutlineEntry>>(emptyList()) }
    var loaded by remember(input) { mutableStateOf(false) }
    var readFailed by remember(input) { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var dialog by remember { mutableStateOf<BookmarkDialog?>(null) }
    val untitled = stringResource(R.string.bookmark_untitled)

    LaunchedEffect(input, waitingForPassword) {
        if (waitingForPassword) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                readOutline(input.file, input.password)
            }
        }
        result.onSuccess { entries = it; loaded = true; readFailed = false }
            .onFailure { readFailed = true }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.tool_edit_bookmarks_desc), style = MaterialTheme.typography.bodyLarge)

        if (readFailed) {
            Text(
                stringResource(R.string.bookmarks_read_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (loaded && entries.isEmpty()) {
            Text(stringResource(R.string.bookmarks_empty), style = MaterialTheme.typography.bodyMedium)
        }

        entries.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (entry.depth * 20).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    entry.title.ifBlank { untitled },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.bookmark_page_short, entry.pageIndex + 1),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Box {
                    IconButton(onClick = { menuFor = entry.id }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.bookmark_more_options))
                    }
                    DropdownMenu(expanded = menuFor == entry.id, onDismissRequest = { menuFor = null }) {
                        MenuItem(R.string.bookmark_rename) { dialog = BookmarkDialog.Rename(entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_change_page) { dialog = BookmarkDialog.ChangePage(entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_move_up) { entries = OutlineTree.moveUp(entries, entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_move_down) { entries = OutlineTree.moveDown(entries, entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_indent) { entries = OutlineTree.indent(entries, entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_outdent) { entries = OutlineTree.outdent(entries, entry.id); menuFor = null }
                        MenuItem(R.string.bookmark_delete) { entries = OutlineTree.delete(entries, entry.id); menuFor = null }
                    }
                }
            }
            HorizontalDivider()
        }

        OutlinedButton(onClick = { dialog = BookmarkDialog.Add }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.bookmark_add), modifier = Modifier.padding(start = 8.dp))
        }
        Button(
            onClick = { onSave(entries, untitled) },
            enabled = loaded,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.tool_start)) }
    }

    dialog?.let { d ->
        val current = (d as? BookmarkDialog.Rename)?.let { r -> entries.firstOrNull { it.id == r.id } }
            ?: (d as? BookmarkDialog.ChangePage)?.let { c -> entries.firstOrNull { it.id == c.id } }
        BookmarkFieldsDialog(
            showTitle = d !is BookmarkDialog.ChangePage,
            showPage = d !is BookmarkDialog.Rename,
            initialTitle = current?.title ?: "",
            initialPage = (current?.pageIndex ?: 0) + 1,
            onDismiss = { dialog = null },
            onConfirm = { title, page ->
                val pageIndex = (page - 1).coerceAtLeast(0)
                entries = when (d) {
                    is BookmarkDialog.Add -> OutlineTree.add(entries, null, title, pageIndex)
                    is BookmarkDialog.Rename -> OutlineTree.rename(entries, d.id, title)
                    is BookmarkDialog.ChangePage -> OutlineTree.setPage(entries, d.id, pageIndex)
                }
                dialog = null
            },
        )
    }
}

@Composable
private fun MenuItem(labelRes: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(labelRes)) }, onClick = onClick)
}

@Composable
private fun BookmarkFieldsDialog(
    showTitle: Boolean,
    showPage: Boolean,
    initialTitle: String,
    initialPage: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String, page: Int) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var page by remember { mutableStateOf(initialPage.toString()) }
    val pageNumber = page.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showTitle) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.bookmark_title)) },
                        singleLine = true,
                    )
                }
                if (showPage) {
                    OutlinedTextField(
                        value = page,
                        onValueChange = { v -> page = v.filter { it.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.bookmark_page)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, pageNumber ?: 1) },
                enabled = !showPage || pageNumber != null,
            ) { Text(stringResource(R.string.bookmark_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.tool_cancel)) } },
    )
}
