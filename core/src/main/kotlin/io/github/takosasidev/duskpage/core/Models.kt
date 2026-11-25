package io.github.takosasidev.duskpage.core

import java.time.Instant
import java.time.LocalDate

/** 日記の 1 件。同じ日に何件あってもよい。 */
data class JournalEntry(
    val id: Long = 0L,
    val date: LocalDate,
    val title: String? = null,
    val body: String,
    /** 1〜5。付けていなければ null(気分の集計から外れる)。 */
    val moodLevel: Int? = null,
    val tagIds: List<Long> = emptyList(),
    /** 添付写真のファイル名。実体はアプリの中の photos フォルダにある。 */
    val photos: List<String> = emptyList(),
    val promptUsedId: Long? = null,
    val createdAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
)

data class Tag(
    val id: Long = 0L,
    val name: String,
    val colorArgb: Int,
)

data class WritingPrompt(
    val id: Long,
    val text: String,
    val category: String,
)

enum class FontSize { SMALL, MEDIUM, LARGE }
enum class LineSpacing { COMPACT, NORMAL, RELAXED }
enum class ThemeColorMode { DYNAMIC, MANUAL }
enum class DarkMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val writingReminderEnabled: Boolean = false,
    /** "HH:mm"。読めない値は [ReminderRule.parseTime] が null にする。 */
    val writingReminderTime: String? = null,
    val fontSize: FontSize = FontSize.MEDIUM,
    val lineSpacing: LineSpacing = LineSpacing.NORMAL,
    val themeColorMode: ThemeColorMode = ThemeColorMode.DYNAMIC,
    val manualThemeColor: Int? = null,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val autoBackupEnabled: Boolean = false,
    val autoBackupIntervalDays: Int = 7,
    val autoBackupKeepCount: Int = 5,
    val lastAutoBackupAt: Instant? = null,
    val appLockEnabled: Boolean = false,
    /** 新しい記録を書く画面に質問を出すか。 */
    val promptEnabled: Boolean = true,
)

object Mood {
    const val MIN = 1
    const val MAX = 5
    val levels = MIN..MAX

    /** 範囲の外の値は「付けていない」として扱う。 */
    fun valid(level: Int?): Int? = level?.takeIf { it in levels }

    fun label(level: Int): String = when (level) {
        1 -> "とても低い"
        2 -> "低い"
        3 -> "ふつう"
        4 -> "良い"
        5 -> "とても良い"
        else -> "未記入"
    }
}
