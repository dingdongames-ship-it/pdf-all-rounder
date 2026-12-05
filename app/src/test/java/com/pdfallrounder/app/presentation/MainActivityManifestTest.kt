package com.pdfallrounder.app.presentation

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MainActivityManifestTest {

    /**
     * The current screen lives in a plain `remember`, so a recreated Activity would drop the
     * user out of a running tool. Rotation and window resizes must not recreate it.
     */
    @Test
    fun rotationDoesNotRecreateMainActivity() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val info = app.packageManager.getActivityInfo(
            ComponentName(app, "com.pdfallrounder.app.presentation.MainActivity"),
            0,
        )
        val needed = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or
            ActivityInfo.CONFIG_SCREEN_LAYOUT or ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or
            ActivityInfo.CONFIG_KEYBOARD_HIDDEN
        assertEquals(needed, info.configChanges and needed)
    }
}
