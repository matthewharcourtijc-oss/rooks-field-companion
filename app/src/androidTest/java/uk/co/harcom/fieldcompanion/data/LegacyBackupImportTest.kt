package uk.co.harcom.fieldcompanion.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyBackupImportTest {
    @Test
    fun parsesAndMapsPwaRecordsWithoutChangingTheirMeaning() {
        val now = System.currentTimeMillis()
        val raw = """
            {
              "version": "v0.9.9",
              "exported": "2026-12-23T20:00:00.000Z",
              "tasks": [{"id":"task-1","text":"Check water filter","completed":true,"createdAt":$now}],
              "notes": [{"id":"note-1","title":"Route","text":"North ridge approach","createdAt":$now}],
              "logs": [{"id":"log-1","text":"Camp established","timestamp":$now}]
            }
        """.trimIndent()

        val batch = parseLegacyBackup(raw)

        assertEquals(1, batch.tasks.size)
        assertEquals("pwa-task:task-1", batch.tasks.single().id)
        assertEquals("Check water filter", batch.tasks.single().title)
        assertTrue(batch.tasks.single().isComplete)
        assertEquals(1, batch.notes.size)
        assertEquals("Route", batch.notes.single().title)
        assertEquals("North ridge approach", batch.notes.single().body)
        assertEquals(1, batch.logs.size)
        assertEquals("Camp established", batch.logs.single().body)
    }

    @Test
    fun rejectsEncryptedBackupsAndMalformedRecordsBeforeDatabaseAccess() {
        val encrypted = """{"format":"harcom-encrypted-backup-v1"}"""
        val encryptedFailure = runCatching { parseLegacyBackup(encrypted) }.exceptionOrNull()
        assertTrue(encryptedFailure?.message?.contains("encrypted PWA backup") == true)

        val malformed = """{"tasks":[{"id":"x","text":"Missing completion","createdAt":1}],"notes":[],"logs":[]}"""
        assertTrue(runCatching { parseLegacyBackup(malformed) }.isFailure)

        val stringTimestamp = """{"tasks":[{"id":"x","text":"Bad timestamp","completed":false,"createdAt":"not-a-number"}],"notes":[],"logs":[]}"""
        assertTrue(runCatching { parseLegacyBackup(stringTimestamp) }.isFailure)

        val invalidTitle = """{"tasks":[],"notes":[{"id":"n","title":42,"text":"Body","createdAt":1}],"logs":[]}"""
        assertTrue(runCatching { parseLegacyBackup(invalidTitle) }.isFailure)
    }

    @Test
    fun rejectsDuplicateIdsAndOversizedInput() {
        val now = System.currentTimeMillis()
        val duplicate = """
            {"tasks":[
              {"id":"same","text":"First","completed":false,"createdAt":$now},
              {"id":"same","text":"Second","completed":false,"createdAt":$now}
            ],"notes":[],"logs":[]}
        """.trimIndent()
        assertTrue(runCatching { parseLegacyBackup(duplicate) }.isFailure)
        assertTrue(runCatching { parseLegacyBackup(" ".repeat(2 * 1024 * 1024 + 1)) }.isFailure)
    }
}
