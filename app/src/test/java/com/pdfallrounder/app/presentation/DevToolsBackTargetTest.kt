package com.pdfallrounder.app.presentation

import com.pdfallrounder.app.presentation.ui.devtools.DevToolId
import org.junit.Assert.assertEquals
import org.junit.Test

class DevToolsBackTargetTest {
    @Test
    fun devToolGoesBackToDevToolsList() {
        DevToolId.entries.forEach { id ->
            assertEquals(Screen.DevTools, Screen.DevTool(id).backTarget(firstRun = false))
        }
        assertEquals(Screen.DevTools, Screen.DevTool(DevToolId.JSON).backTarget(false))
    }

    @Test
    fun devToolsListGoesBackToTools() {
        assertEquals(Screen.Tools, Screen.DevTools.backTarget(false))
    }

    @Test
    fun toolsGoesBackToFileList() {
        assertEquals(Screen.FileList, Screen.Tools.backTarget(false))
    }
}
