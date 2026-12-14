package com.modernsmbsync.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun migration1To2KeepsRowsAndAddsFilteredFilesZero() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO copy_operations (id, started_at, finished_at, status, source_display_path, " +
                    "target_display_path, total_files, total_bytes, copied_files, skipped_files, failed_files, " +
                    "bytes_transferred) VALUES ('op1', 10, 20, 'COMPLETED', 'DCIM', '\\\\nas\\photos', 5, 500, 3, 1, 1, 300)",
            )
        }

        helper.runMigrationsAndValidate(DB, 2, true, AppDatabase.MIGRATION_1_2).use { db ->
            db.query("SELECT status, total_files, copied_files, bytes_transferred, filtered_files FROM copy_operations")
                .use { c ->
                    c.moveToFirst()
                    assertEquals("COMPLETED", c.getString(0))
                    assertEquals(5, c.getInt(1))
                    assertEquals(3, c.getInt(2))
                    assertEquals(300L, c.getLong(3))
                    assertEquals(0, c.getInt(4))
                }
        }
    }

    private companion object {
        const val DB = "migration-test"
    }
}
