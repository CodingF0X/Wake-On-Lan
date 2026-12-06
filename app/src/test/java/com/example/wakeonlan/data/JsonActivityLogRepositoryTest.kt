package com.example.wakeonlan.data

import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.ActivityLogEvent
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JsonActivityLogRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Test
    fun `appendLog writes entries to activity_logs json and reloads across instances`() =
        runTest(testDispatcher) {
            val file = File(tempFolder.root, JsonActivityLogRepository.FILE_NAME)
            val repo1 = JsonActivityLogRepository(
                logsFile = file,
                ioDispatcher = testDispatcher,
                codec = SimpleTestCodec,
            )

            val first = sampleEntry("id-1", "10:00:01")
            val second = sampleEntry("id-2", "10:00:02")

            assertEquals(listOf(first), repo1.appendLog(first))
            assertEquals(listOf(first, second), repo1.appendLog(second))
            assertTrue(file.exists())

            val repo2 = JsonActivityLogRepository(
                logsFile = file,
                ioDispatcher = testDispatcher,
                codec = SimpleTestCodec,
            )
            assertEquals(listOf(first, second), repo2.loadLogs())
        }

    @Test
    fun `appendLog clears activity_logs json automatically when reaching 1000 entries`() =
        runTest(testDispatcher) {
            val file = File(tempFolder.root, JsonActivityLogRepository.FILE_NAME)
            val repo = JsonActivityLogRepository(
                logsFile = file,
                ioDispatcher = testDispatcher,
                codec = SimpleTestCodec,
            )

            repeat(999) { index ->
                val result = repo.appendLog(sampleEntry("id-$index", "10:00:00"))
                assertEquals(index + 1, result.size)
            }

            // 1000th entry triggers automatic clear
            val afterThousand = repo.appendLog(sampleEntry("id-999", "10:00:01"))
            assertTrue(afterThousand.isEmpty())

            val reloaded = JsonActivityLogRepository(
                logsFile = file,
                ioDispatcher = testDispatcher,
                codec = SimpleTestCodec,
            ).loadLogs()
            assertTrue(reloaded.isEmpty())

            // Next entry starts a fresh batch
            val afterReset = repo.appendLog(sampleEntry("id-1000", "10:00:02"))
            assertEquals(1, afterReset.size)
            assertEquals("id-1000", afterReset.single().id)
        }

    @Test
    fun `clearLogs empties activity_logs json before reaching limit`() = runTest(testDispatcher) {
        val file = File(tempFolder.root, JsonActivityLogRepository.FILE_NAME)
        val repo = JsonActivityLogRepository(
            logsFile = file,
            ioDispatcher = testDispatcher,
            codec = SimpleTestCodec,
        )

        repo.appendLog(sampleEntry("id-1", "10:00:00"))
        repo.appendLog(sampleEntry("id-2", "10:00:01"))
        repo.clearLogs()

        assertTrue(repo.loadLogs().isEmpty())
        assertTrue(
            JsonActivityLogRepository(
                logsFile = file,
                ioDispatcher = testDispatcher,
                codec = SimpleTestCodec,
            ).loadLogs().isEmpty(),
        )
    }

    @Test
    fun `loadLogs recovers cleanly from corrupt file content`() = runTest(testDispatcher) {
        val file = File(tempFolder.root, JsonActivityLogRepository.FILE_NAME)
        file.writeText("{not-valid-json")

        val repo = JsonActivityLogRepository(
            logsFile = file,
            ioDispatcher = testDispatcher,
            codec = SimpleTestCodec,
        )
        assertTrue(repo.loadLogs().isEmpty())
    }

    @Test
    fun `loadLogs ignores an oversized file to protect memory`() = runTest(testDispatcher) {
        val file = File(tempFolder.root, JsonActivityLogRepository.FILE_NAME)
        // Otherwise-valid content padded beyond the 2 MB safety limit
        val padding = " ".repeat((2 * 1024 * 1024) + 1)
        file.writeText("[\nid-1|10:00:00\n$padding]")

        val repo = JsonActivityLogRepository(
            logsFile = file,
            ioDispatcher = testDispatcher,
            codec = SimpleTestCodec,
        )
        assertTrue(repo.loadLogs().isEmpty())
    }

    private fun sampleEntry(id: String, timestamp: String): ActivityLogEntry = ActivityLogEntry(
        id = id,
        timestamp = timestamp,
        event = ActivityLogEvent.EnteredSleepMode,
    )

    private object SimpleTestCodec : ActivityLogCodec {
        override fun encode(entries: List<ActivityLogEntry>): String {
            if (entries.isEmpty()) return "[]"
            return entries.joinToString(separator = "\n", prefix = "[\n", postfix = "\n]") { entry ->
                "${entry.id}|${entry.timestamp}"
            }
        }

        override fun decode(rawJson: String): List<ActivityLogEntry>? {
            val trimmed = rawJson.trim()
            if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return null
            val body = trimmed.removePrefix("[").removeSuffix("]").trim()
            if (body.isEmpty()) return emptyList()
            return body.lines().mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size != 2) return@mapNotNull null
                ActivityLogEntry(
                    id = parts[0],
                    timestamp = parts[1],
                    event = ActivityLogEvent.EnteredSleepMode,
                )
            }
        }
    }
}
