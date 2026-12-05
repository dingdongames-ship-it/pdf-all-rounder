package com.pdfallrounder.app.presentation.ui.devtools

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.lifecycle.ViewModel

/** Holds a tool's text fields in memory only, so rotation keeps them and leaving clears them. */
class DevToolViewModel : ViewModel() {
    val inputs: SnapshotStateMap<String, String> = mutableStateMapOf()
    var usedTool: Boolean = false

    /** Toolbar Clear: empties the fields but keeps [usedTool], since the tool was still used. */
    fun clearInputs() {
        inputs.clear()
    }

    /** Leaving the screen: forgets everything. */
    fun clear() {
        inputs.clear()
        usedTool = false
    }
}
