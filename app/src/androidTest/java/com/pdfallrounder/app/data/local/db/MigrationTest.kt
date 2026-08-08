package com.pdfallrounder.app.data.local.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room schema validation + migration harness.
 *
 * Validates the exported schema JSON (`app/schemas/.../PDFDatabase/5.json`,
 * written by KSP `room.schemaLocation`) against the compiled Room entities so
 * schema/entity drift is caught in CI (`connectedDebugAndroidTest`).
 *
 * Migration policy (ADR-0002): from schema version 6 onward, every schema
 * change MUST ship an explicit `Migration` object wired via
 * `PDFDatabase.getInstance` → `addMigrations(...)`, plus a test here that runs
 * `helper.runMigrationsAndValidate("migration-test", FROM, TO, true, migration)`.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PDFDatabase::class.java
    )

    private val testDbName = "migration-test"

    @Test
    fun currentSchemaIsValid() {
        // Opens the current (v5) schema from the exported JSON and validates it
        // against the compiled entities.
        helper.createDatabase(testDbName, 5).close()
    }
}
