package com.pdfallrounder.app.presentation.ui.devtools

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.lifecycle.ViewModel

/** Holds a tool's text fields in memory only, so rotation keeps them and leaving clears them. */
class DevToolViewModel : ViewModel() {
    val inputs: SnapshotStateMap<String, String> = mutableStateMapOf()
    var usedTool: Boolean = false

    fun clear() {
        inputs.clear()
        usedTool = false
    }
}
