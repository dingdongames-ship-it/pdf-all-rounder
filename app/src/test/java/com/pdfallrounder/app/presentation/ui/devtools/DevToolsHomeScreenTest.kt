package com.pdfallrounder.app.presentation.ui.devtools

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DevToolsHomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun title(t: DevToolId) = context.getString(t.titleRes)

    @Test
    fun listsAllTenTools() {
        composeRule.setContent { DevToolsHomeScreen(onBack = {}, onOpenTool = {}) }
        assertEquals(10, DevToolId.entries.size)
        DevToolId.entries.forEach { composeRule.onNodeWithText(title(it)).assertIsDisplayed() }
    }

    @Test
    fun searchFilters() {
        composeRule.setContent { DevToolsHomeScreen(onBack = {}, onOpenTool = {}) }
        composeRule.onNode(hasSetTextAction()).performTextInput("hash")
        composeRule.onNodeWithText("Hash generator").assertIsDisplayed()
        DevToolId.entries.filter { it != DevToolId.HASH }.forEach {
            composeRule.onNodeWithText(title(it)).assertDoesNotExist()
        }
    }

    @Test
    fun tapOpensTool() {
        var opened: DevToolId? = null
        composeRule.setContent { DevToolsHomeScreen(onBack = {}, onOpenTool = { opened = it }) }
        composeRule.onNodeWithText(title(DevToolId.JSON)).performClick()
        assertEquals(DevToolId.JSON, opened)
    }

    @Test
    fun blankQueryReturnsAll() {
        val all = DevToolId.entries.toList()
        assertEquals(all, filterTools(all, "  ") { context.getString(it.titleRes) })
        assertEquals(all, filterTools(all, "") { context.getString(it.titleRes) })
    }

    @Test
    fun filterIsCaseInsensitive() {
        val all = DevToolId.entries.toList()
        val r = filterTools(all, "jwt") { context.getString(it.titleRes) + " " + context.getString(it.descRes) }
        assertEquals(listOf(DevToolId.JWT), r)
    }
}
