package dev.takeoff.data

import dev.takeoff.a11y.ActionLogEntry
import dev.takeoff.a11y.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChatHistoryStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun savesLoadsUpdatesAndDeletesSessions() {
        val file = File(tempFolder.root, "history.json")
        val store = ChatHistoryStore(file)

        val entries1 = listOf(
            ActionLogEntry(1L, 1000L, "Open WhatsApp", "Text", isLocal = false, role = ChatRole.USER),
            ActionLogEntry(2L, 1100L, "Opened WhatsApp", "Executor", isLocal = true, role = ChatRole.ACTION),
        )
        val s1 = ChatSessionRecord(
            id = "s1",
            title = ChatHistoryStore.deriveTitle(entries1),
            createdAtMs = 1000L,
            updatedAtMs = 1100L,
            entries = entries1,
        )

        val entries2 = listOf(
            ActionLogEntry(3L, 2000L, "Open Settings", "Voice", isLocal = false, role = ChatRole.USER),
        )
        val s2 = ChatSessionRecord(
            id = "s2",
            title = ChatHistoryStore.deriveTitle(entries2),
            createdAtMs = 2000L,
            updatedAtMs = 2000L,
            entries = entries2,
        )

        store.upsertSession(s1)
        store.upsertSession(s2)

        val loaded = store.loadAll()
        assertEquals(2, loaded.size)
        assertEquals("s2", loaded[0].id)
        assertEquals("Open WhatsApp", loaded[1].title)
        assertEquals(2, loaded[1].entries.size)

        val afterDelete = store.deleteSession("s1")
        assertEquals(1, afterDelete.size)
        assertEquals("s2", afterDelete.first().id)

        assertTrue(store.clearAll().isEmpty())
        assertTrue(store.loadAll().isEmpty())
    }
}
