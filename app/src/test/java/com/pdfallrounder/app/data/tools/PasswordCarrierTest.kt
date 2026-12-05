package com.pdfallrounder.app.data.tools

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class PasswordCarrierTest {

    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun twoPagePdf(file: File, password: String? = null): File {
        PDDocument().use { doc ->
            repeat(2) { doc.addPage(PDPage()) }
            if (password != null) {
                // AES-128 with a user password, as a locked file typically arrives.
                doc.protect(StandardProtectionPolicy(password, password, AccessPermission()).apply { encryptionKeyLength = 128 })
            }
            doc.save(file)
        }
        return file
    }

    private fun assertLockedWith(file: File, password: String) {
        try {
            PDDocument.load(file).use { fail("opened without a password") }
        } catch (_: InvalidPasswordException) {
        }
        PDDocument.load(file, password).use { doc ->
            assertTrue(doc.isEncrypted)
            assertEquals(256, doc.encryption.length)
            assertEquals(2, doc.numberOfPages)
        }
    }

    /** Flatten and Crop save through PDFium, which keeps the input's /Encrypt in the output. */
    @Test fun reappliesToAnOutputThatIsStillEncrypted() {
        val out = twoPagePdf(tmp.newFile("still-locked.pdf"), password = "s3cret")

        PasswordCarrier.reapply(out, "s3cret")

        assertLockedWith(out, "s3cret")
    }

    @Test fun protectsAnUnencryptedOutput() {
        val out = twoPagePdf(tmp.newFile("plain.pdf"))

        PasswordCarrier.reapply(out, "s3cret")

        assertLockedWith(out, "s3cret")
    }

    @Test fun leavesTheOutputAloneWithoutAPassword() {
        val out = twoPagePdf(tmp.newFile("plain.pdf"))
        val before = out.readBytes()

        PasswordCarrier.reapply(out, null)

        assertTrue(before.contentEquals(out.readBytes()))
        PDDocument.load(out).use { assertFalse(it.isEncrypted) }
    }
}
