package io.github.takosasidev.duskpage.core

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupFormatTest {
    private val at = Instant.parse("2026-11-25T03:04:05Z")

    private val tags = listOf(Tag(1, "仕事", 0xFF6F8FAF.toInt()), Tag(2, "運動, \"外\"", -1))

    private val entries = listOf(
        JournalEntry(
            id = 1,
            date = LocalDate.of(2026, 11, 25),
            title = "題, \"引用\"",
            body = "  1 行目\r\n2 行目,カンマ\n\"引用符\"\n\n最後に空白  ",
            moodLevel = 4,
            tagIds = listOf(1, 2),
            photos = listOf("a-1.jpg", "b.jpg"),
            promptUsedId = 7,
            createdAt = at,
            updatedAt = at.plusSeconds(60),
        ),
        JournalEntry(id = 2, date = LocalDate.of(2026, 11, 24), body = "", createdAt = at, updatedAt = at),
    )

    private fun texts(
        manifest: String? = BackupFormat.manifest(1, "0.1.0", at, entries.size, tags.size, 2),
        entriesCsv: String? = BackupFormat.entriesCsv(entries),
    ): Map<String, String> = buildMap {
        manifest?.let { put(BackupFormat.ENTRY_MANIFEST, it) }
        entriesCsv?.let { put(BackupFormat.ENTRY_ENTRIES, it) }
        put(BackupFormat.ENTRY_TAGS, BackupFormat.tagsCsv(tags))
        put(BackupFormat.ENTRY_SETTINGS, BackupFormat.settingsProperties(AppSettings()))
    }

    @Test
    fun CSV_は改行と引用符とカンマと前後の空白を保って往復する() {
        val fields = listOf("a,b", "c\"d", "e\r\nf", " g ", "", null, "\n")
        val parsed = Csv.parseRows(Csv.row(fields) + Csv.row(listOf("x")))
        assertEquals(listOf(listOf("a,b", "c\"d", "e\r\nf", " g ", "", "", "\n"), listOf("x")), parsed)
        assertEquals(emptyList(), Csv.parseRows(""))
        // 最後に改行が無くても最後の行を読む
        assertEquals(listOf(listOf("a", "b")), Csv.parseRows("a,b"))
    }

    @Test
    fun 記録とタグは書き出して読み戻すと同じになる() {
        assertEquals(entries, BackupFormat.parseEntriesCsv(BackupFormat.entriesCsv(entries)))
        assertEquals(tags, BackupFormat.parseTagsCsv(BackupFormat.tagsCsv(tags)))
    }

    @Test
    fun 全体を検証して組み立てる() {
        val r = BackupFormat.parse(texts(), supportedSchemaVersion = 1)
        assertIs<BackupParse.Ok>(r)
        assertEquals(entries, r.content.entries)
        assertEquals(tags, r.content.tags)
        assertEquals(at, r.content.exportedAt)
        assertEquals("0.1.0", r.content.appVersionName)
        assertEquals(emptyList(), r.content.warnings)
    }

    @Test
    fun 新しい版のバックアップは取り込まない() {
        val r = BackupFormat.parse(texts(manifest = BackupFormat.manifest(2, "9.9", at, 2, 2, 0)), 1)
        assertIs<BackupParse.Incompatible>(r)
        assertTrue(r.message.contains("新しい版"))
        // 古い版は読む
        assertNull(BackupFormat.validateManifest(BackupFormat.manifest(1, "0.1.0", at, 0, 0, 0), 3))
    }

    @Test
    fun manifest_や_entries_が無ければ取り込まない() {
        assertIs<BackupParse.Incompatible>(BackupFormat.parse(texts(manifest = null), 1))
        assertIs<BackupParse.Incompatible>(BackupFormat.parse(texts(entriesCsv = null), 1))
        assertNotNull(BackupFormat.validateManifest("schemaVersion=abc", 1))
        assertNotNull(BackupFormat.validateManifest("schemaVersion=0", 1))
        assertNotNull(BackupFormat.validateManifest("", 1))
    }

    @Test
    fun 読めない行は落とし_件数が合わなければ注意を付ける() {
        val broken = BackupFormat.entriesCsv(entries) +
            Csv.row(listOf("x", "2026-11-01", null, "ID が数字でない")) +
            Csv.row(listOf("9", "2026-13-40", null, "日付が無い日")) +
            Csv.row(listOf("1", "2026-11-02", null, "ID が重なる"))
        val r = BackupFormat.parse(texts(manifest = BackupFormat.manifest(1, "0.1.0", at, 5, 2, 0), entriesCsv = broken), 1)
        assertIs<BackupParse.Ok>(r)
        assertEquals(listOf(1L, 2L), r.content.entries.map { it.id })
        assertEquals(entries[0].body, r.content.entries[0].body)
        assertEquals(1, r.content.warnings.size)
    }

    @Test
    fun 無いタグを指す_ID_と_範囲の外の気分は捨てる() {
        val odd = listOf(
            JournalEntry(id = 5, date = LocalDate.of(2026, 1, 1), body = "b", moodLevel = 9, tagIds = listOf(1, 99)),
        )
        val r = BackupFormat.parse(
            texts(manifest = BackupFormat.manifest(1, "0.1.0", at, 1, 2, 0), entriesCsv = BackupFormat.entriesCsv(odd)),
            1,
        )
        assertIs<BackupParse.Ok>(r)
        assertEquals(listOf(1L), r.content.entries.single().tagIds)
        assertNull(r.content.entries.single().moodLevel)
    }

    @Test
    fun 記録があったはずなのに1件も読めないバックアップは取り込まない() {
        val r = BackupFormat.parse(texts(entriesCsv = "foo,bar\r\n1,2\r\n"), 1)
        assertIs<BackupParse.Incompatible>(r)
        assertTrue(r.message.contains("1 件も読めません"))
        // もともと 0 件のバックアップは、そのまま取り込める
        val empty = BackupFormat.parse(
            texts(manifest = BackupFormat.manifest(1, "0.1.0", at, 0, 2, 0), entriesCsv = BackupFormat.entriesCsv(emptyList())),
            1,
        )
        assertIs<BackupParse.Ok>(empty)
        assertEquals(emptyList(), empty.content.warnings)
    }

    @Test
    fun 記録が指す写真が足りなければ注意を返す() {
        assertNull(BackupFormat.missingPhotosWarning(entries, setOf("a-1.jpg", "b.jpg", "other.jpg")))
        assertTrue(BackupFormat.missingPhotosWarning(entries, setOf("a-1.jpg"))!!.contains("写真 1 枚"))
        assertNull(BackupFormat.missingPhotosWarning(emptyList(), emptySet()))
    }

    @Test
    fun 見出しが別物の_CSV_は何も読まない() {
        assertEquals(emptyList(), BackupFormat.parseEntriesCsv("foo,bar\r\n1,2\r\n"))
        assertEquals(emptyList(), BackupFormat.parseTagsCsv(""))
    }

    @Test
    fun 設定は往復し_この端末だけの物は今の値を保つ() {
        val saved = AppSettings(
            writingReminderEnabled = true,
            writingReminderTime = "21:30",
            fontSize = FontSize.LARGE,
            lineSpacing = LineSpacing.RELAXED,
            themeColorMode = ThemeColorMode.MANUAL,
            manualThemeColor = -123,
            darkMode = DarkMode.DARK,
            autoBackupEnabled = true,
            autoBackupIntervalDays = 3,
            autoBackupKeepCount = 9,
            promptEnabled = false,
        )
        val current = AppSettings(appLockEnabled = true, lastAutoBackupAt = at)
        val restored = BackupFormat.parseSettings(BackupFormat.settingsProperties(saved), current)
        assertEquals(saved.copy(appLockEnabled = true, lastAutoBackupAt = at), restored)
    }

    @Test
    fun 設定の読めない値は今の値のまま() {
        val text = "fontSize=HUGE\nautoBackupIntervalDays=0\nwritingReminderTime=99:99\npromptEnabled=maybe\n"
        assertEquals(AppSettings(), BackupFormat.parseSettings(text))
        assertEquals(AppSettings(), BackupFormat.parseSettings(null))
    }

    @Test
    fun zip_の中の写真の名前は_photos_直下の安全な名前だけ() {
        assertEquals("a-1.jpg", BackupFormat.photoEntryName("photos/a-1.jpg"))
        assertNull(BackupFormat.photoEntryName("photos/../databases/x"))
        assertNull(BackupFormat.photoEntryName("photos/sub/a.jpg"))
        assertNull(BackupFormat.photoEntryName("photos/..\\a.jpg"))
        assertNull(BackupFormat.photoEntryName("photos/"))
        assertNull(BackupFormat.photoEntryName("other/a.jpg"))
        assertNull(BackupFormat.photoEntryName("entries.csv"))
        assertNull(BackupFormat.photoEntryName(null))
    }

    @Test
    fun パスワードが無いか短ければ注意を出す() {
        assertTrue(BackupFormat.passwordAdvice("")!!.contains("強くおすすめ"))
        assertTrue(BackupFormat.passwordAdvice("1234567")!!.contains("8 文字以上"))
        assertNull(BackupFormat.passwordAdvice("12345678"))
    }
}
