package io.github.takosasidev.duskpage

import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.data.EntryEntity
import io.github.takosasidev.duskpage.data.toEntity
import io.github.takosasidev.duskpage.data.toModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class EntryMappingTest {
    private val at = Instant.ofEpochMilli(1_795_000_000_000L)

    @Test
    fun 記録は_DB_の行にして戻すと同じになる() {
        val entry = JournalEntry(
            id = 3,
            date = LocalDate.of(2026, 11, 25),
            title = "題",
            body = "本文\n2 行目",
            moodLevel = 4,
            tagIds = listOf(1, 5),
            photos = listOf("a-1.jpg", "b.jpg"),
            promptUsedId = 7,
            createdAt = at,
            updatedAt = at.plusSeconds(5),
        )
        val row = entry.toEntity()
        assertEquals("2026-11-25", row.date)
        assertEquals("[1,5]", row.tagIds)
        assertEquals(entry, row.toModel())
    }

    @Test
    fun 写真が無ければ列は空_気分の範囲の外は無しにする() {
        val row = JournalEntry(id = 1, date = LocalDate.of(2026, 1, 1), body = "", moodLevel = 9, createdAt = at, updatedAt = at)
            .toEntity()
        assertNull(row.photoUris)
        assertNull(row.moodLevel)
        assertEquals(emptyList<String>(), row.toModel().photos)
    }

    @Test
    fun 壊れた日付の行でも落ちずに_作成日に寄せる() {
        val row = EntryEntity(
            id = 1, date = "こわれた", title = null, body = "b", moodLevel = null, tagIds = "[]",
            photoUris = null, promptUsedId = null, createdAtEpochMilli = 86_400_000L * 3, updatedAtEpochMilli = 0,
        )
        assertEquals(LocalDate.of(1970, 1, 4), row.toModel().date)
    }
}
