package io.github.takosasidev.duskpage.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object EntryRules {
    const val MAX_TITLE = 80

    fun normalizeTitle(raw: String?): String? = raw?.trim()?.take(MAX_TITLE)?.ifEmpty { null }

    /** 書きやすさを優先して、どれか 1 つでも入っていれば保存できる(気分だけ、写真だけでもよい)。 */
    fun hasContent(title: String?, body: String, mood: Int?, photoCount: Int): Boolean =
        body.isNotBlank() || !title.isNullOrBlank() || mood != null || photoCount > 0

    /** 一覧に出す本文の頭。改行と続く空白を 1 つの空白に畳む。 */
    fun excerpt(body: String, max: Int = 120): String {
        val flat = body.trim().replace(Regex("\\s+"), " ")
        return if (flat.length <= max) flat else flat.take(max) + "…"
    }
}

/** 検索の条件。全部が空なら絞り込まない。 */
data class EntryQuery(
    val keyword: String = "",
    val tagIds: Set<Long> = emptySet(),
    val moods: Set<Int> = emptySet(),
) {
    val isEmpty: Boolean get() = keyword.isBlank() && tagIds.isEmpty() && moods.isEmpty()
}

object EntryFilter {
    /**
     * 語は空白(全角も)で区切り、全部の語が題か本文にある記録だけを残す。大文字と小文字は区別しない。
     * タグは選んだ全部を持つ記録、気分は選んだどれかに当たる記録。
     */
    fun apply(entries: List<JournalEntry>, query: EntryQuery): List<JournalEntry> {
        if (query.isEmpty) return entries
        val terms = query.keyword.split(Regex("[\\s\\u3000]+")).filter { it.isNotEmpty() }
        return entries.filter { e ->
            terms.all { t -> e.body.contains(t, ignoreCase = true) || e.title?.contains(t, ignoreCase = true) == true } &&
                e.tagIds.containsAll(query.tagIds) &&
                (query.moods.isEmpty() || e.moodLevel in query.moods)
        }
    }
}

object Tags {
    const val MAX_NAME = 20

    /** タグの色の候補(ARGB)。落ち着いた色だけにしている。 */
    val palette: List<Int> = listOf(
        0xFF6F8FAF.toInt(), 0xFF7FA79B.toInt(), 0xFFA3B18A.toInt(), 0xFFD4A373.toInt(),
        0xFFC98B8B.toInt(), 0xFF9A8FB8.toInt(), 0xFF8C9AA6.toInt(), 0xFFB5A27C.toInt(),
    )

    fun normalizeName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)

    fun findByName(tags: List<Tag>, name: String): Tag? {
        val n = normalizeName(name)
        return tags.firstOrNull { it.name.equals(n, ignoreCase = true) }
    }

    /** タグごとの使った回数。列に持たず、記録から数える(ずれないため)。 */
    fun useCounts(entries: List<JournalEntry>): Map<Long, Int> =
        entries.flatMap { it.tagIds.distinct() }.groupingBy { it }.eachCount()

    /** 入力の途中に出す候補。まだ付けていないタグを、よく使う順に出す。 */
    fun suggest(
        query: String,
        tags: List<Tag>,
        counts: Map<Long, Int>,
        selected: Set<Long>,
        limit: Int = 8,
    ): List<Tag> {
        val q = query.trim()
        return tags.asSequence()
            .filter { it.id !in selected && it.name.contains(q, ignoreCase = true) }
            .sortedWith(compareByDescending<Tag> { counts[it.id] ?: 0 }.thenBy { it.name })
            .take(limit)
            .toList()
    }
}

object CalendarGrid {
    /** 日曜始まりの月の表。月の前の空きは null。長さは 7 の倍数にそろえる。 */
    fun cells(month: YearMonth): List<LocalDate?> {
        val lead = month.atDay(1).dayOfWeek.value % 7
        val days = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        return days + List<LocalDate?>((7 - days.size % 7) % 7) { null }
    }
}

object Format {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy年M月d日(E)", Locale.JAPAN)
    private val monthFmt = DateTimeFormatter.ofPattern("yyyy年M月", Locale.JAPAN)

    fun date(date: LocalDate): String = dateFmt.format(date)
    fun month(month: YearMonth): String = monthFmt.format(month)

    /** 平均は小数 1 桁。端末の言語で小数点が変わらないよう Locale を固定する。 */
    fun average(value: Double): String = String.format(Locale.ROOT, "%.1f", value)
}
