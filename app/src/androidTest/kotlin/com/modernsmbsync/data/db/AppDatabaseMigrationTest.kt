package com.modernsmbsync.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a version 1 database from the exported schema and lets Room migrate and validate it.
 * Room's MigrationTestHelper is not used: it needs a newer kotlinx-serialization than the app ships.
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun deleteDatabase() {
        context.deleteDatabase(DB)
    }

    @Test
    fun migration1To2KeepsRowsAndAddsFilteredFilesZero() {
        createVersion1().use { db ->
            db.execSQL(
                "INSERT INTO copy_operations (id, started_at, finished_at, status, source_display_path, " +
                    "target_display_path, total_files, total_bytes, copied_files, skipped_files, failed_files, " +
                    "bytes_transferred) VALUES ('op1', 10, 20, 'COMPLETED', 'DCIM', '\\\\nas\\photos', 5, 500, 3, 1, 1, 300)",
            )
        }

        // Opening runs MIGRATION_1_2 and fails if the result does not match the version 2 entities.
        val room = Room.databaseBuilder(context, AppDatabase::class.java, DB)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()
        try {
            room.openHelper.readableDatabase
                .query(
                    "SELECT status, total_files, copied_files, bytes_transferred, filtered_files FROM copy_operations",
                )
                .use { c ->
                    c.moveToFirst()
                    assertEquals("COMPLETED", c.getString(0))
                    assertEquals(5, c.getInt(1))
                    assertEquals(3, c.getInt(2))
                    assertEquals(300L, c.getLong(3))
                    assertEquals(0, c.getInt(4))
                }
        } finally {
            room.close()
        }
    }

    private fun createVersion1(): SQLiteDatabase {
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("${AppDatabase::class.java.name}/1.json").bufferedReader().use { JSONObject(it.readText()) }
            .getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(DB).apply { parentFile?.mkdirs() }, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = 1
        return db
    }

    private companion object {
        const val DB = "migration-test"
    }
}
