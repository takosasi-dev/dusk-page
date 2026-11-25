package io.github.takosasidev.duskpage.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntriesTest {
    private val day = LocalDate.of(2026, 11, 25)

    private fun entry(id: Long, body: String, title: String? = null, mood: Int? = null, tags: List<Long> = emptyList()) =
        JournalEntry(id = id, date = day, title = title, body = body, moodLevel = mood, tagIds = tags)

    private val entries = listOf(
        entry(1, "朝に Run をした。気持ちいい", mood = 5, tags = listOf(1, 2)),
        entry(2, "仕事が長引いた", title = "残業", mood = 2, tags = listOf(2)),
        entry(3, "散歩と読書", mood = null, tags = emptyList()),
    )

    @Test
    fun 条件が空なら全部を返す() {
        assertEquals(entries, EntryFilter.apply(entries, EntryQuery()))
        assertEquals(entries, EntryFilter.apply(entries, EntryQuery(keyword = "  ")))
    }

    @Test
    fun 語は本文と題を見て大文字小文字を区別しない() {
        assertEquals(listOf(1L), EntryFilter.apply(entries, EntryQuery(keyword = "run")).map { it.id })
        assertEquals(listOf(2L), EntryFilter.apply(entries, EntryQuery(keyword = "残業")).map { it.id })
    }

    @Test
    fun 語が複数なら全部を含む記録だけ_全角の空白でも区切る() {
        assertEquals(listOf(3L), EntryFilter.apply(entries, EntryQuery(keyword = "散歩　読書")).map { it.id })
        assertEquals(emptyList(), EntryFilter.apply(entries, EntryQuery(keyword = "散歩 仕事")))
    }

    @Test
    fun タグは全部を持つ記録_気分はどれかに当たる記録() {
        assertEquals(listOf(1L, 2L), EntryFilter.apply(entries, EntryQuery(tagIds = setOf(2))).map { it.id })
        assertEquals(listOf(1L), EntryFilter.apply(entries, EntryQuery(tagIds = setOf(1, 2))).map { it.id })
        assertEquals(listOf(1L, 2L), EntryFilter.apply(entries, EntryQuery(moods = setOf(2, 5))).map { it.id })
        // 気分で絞ると、気分を付けていない記録は出ない
        assertEquals(emptyList(), EntryFilter.apply(entries, EntryQuery(moods = setOf(3))))
    }

    @Test
    fun 条件は重ねて効く() {
        val q = EntryQuery(keyword = "仕事", tagIds = setOf(2), moods = setOf(2))
        assertEquals(listOf(2L), EntryFilter.apply(entries, q).map { it.id })
    }

    @Test
    fun 何か1つ入っていれば保存できる() {
        assertFalse(EntryRules.hasContent(null, "  \n", null, 0))
        assertTrue(EntryRules.hasContent(null, "a", null, 0))
        assertTrue(EntryRules.hasContent(null, "", 3, 0))
        assertTrue(EntryRules.hasContent(null, "", null, 1))
        assertTrue(EntryRules.hasContent("題", "", null, 0))
    }

    @Test
    fun 題は前後の空白を落とし_空なら無しにする() {
        assertNull(EntryRules.normalizeTitle("   "))
        assertNull(EntryRules.normalizeTitle(null))
        assertEquals("題", EntryRules.normalizeTitle(" 題 "))
    }

    @Test
    fun 一覧の抜き書きは改行を畳んで長さを切る() {
        assertEquals("a b", EntryRules.excerpt("a\n\n  b"))
        assertEquals("aaaaa…", EntryRules.excerpt("a".repeat(10), max = 5))
    }

    @Test
    fun タグの候補はよく使う順で_付けた物は出さない() {
        val tags = listOf(Tag(1, "仕事", 0), Tag(2, "運動", 0), Tag(3, "運転", 0))
        val counts = Tags.useCounts(entries)
        assertEquals(mapOf(1L to 1, 2L to 2), counts)
        assertEquals(listOf(2L, 3L), Tags.suggest("運", tags, counts, emptySet()).map { it.id })
        assertEquals(listOf(3L), Tags.suggest("運", tags, counts, setOf(2L)).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), Tags.suggest("", tags, counts, emptySet()).map { it.id })
    }

    @Test
    fun タグの名前は空白をそろえて長さを切り_同じ名前を探せる() {
        assertEquals("a b", Tags.normalizeName("  a   b "))
        assertEquals(Tags.MAX_NAME, Tags.normalizeName("あ".repeat(50)).length)
        val tags = listOf(Tag(1, "Work", 0))
        assertEquals(1L, Tags.findByName(tags, " work ")?.id)
        assertNull(Tags.findByName(tags, "play"))
    }

    @Test
    fun 月の表は日曜始まりで7の倍数() {
        // 2026 年 11 月 1 日は日曜
        val nov = CalendarGrid.cells(YearMonth.of(2026, 11))
        assertEquals(LocalDate.of(2026, 11, 1), nov.first())
        assertEquals(35, nov.size)
        // 2026 年 12 月 1 日は火曜
        val dec = CalendarGrid.cells(YearMonth.of(2026, 12))
        assertEquals(listOf(null, null, LocalDate.of(2026, 12, 1)), dec.take(3))
        assertEquals(0, dec.size % 7)
        assertEquals(31, dec.count { it != null })
    }

    @Test
    fun ID_の並びは往復できる() {
        assertEquals("[1,22,3]", ListCodec.encodeIds(listOf(1, 22, 3)))
        assertEquals(listOf(1L, 22L, 3L), ListCodec.decodeIds("[1, 22,3]"))
        assertEquals(emptyList(), ListCodec.decodeIds("[]"))
        assertEquals(emptyList(), ListCodec.decodeIds(null))
        assertEquals(listOf(1L), ListCodec.decodeIds("[1,x,1]"))
    }

    @Test
    fun 写真の名前は安全な物だけを通す() {
        val names = listOf("a-1.jpg", "b_2.jpg")
        assertEquals("[\"a-1.jpg\",\"b_2.jpg\"]", ListCodec.encodeNames(names))
        assertEquals(names, ListCodec.decodeNames(ListCodec.encodeNames(names)))
        assertEquals(listOf("ok.jpg"), ListCodec.decodeNames("[\"../x.jpg\",\"ok.jpg\",\"a/b.jpg\",\"..\"]"))
        assertFalse(ListCodec.isSafeFileName(".."))
        assertFalse(ListCodec.isSafeFileName("a\\b.jpg"))
        assertFalse(ListCodec.isSafeFileName(""))
    }

    @Test
    fun 日付と平均の書き方() {
        assertEquals("2026年11月25日(水)", Format.date(day))
        assertEquals("2026年11月", Format.month(YearMonth.of(2026, 11)))
        assertEquals("3.7", Format.average(3.6666))
    }
}
