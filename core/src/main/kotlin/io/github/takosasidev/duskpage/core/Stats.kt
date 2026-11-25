package io.github.takosasidev.duskpage.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

object Streak {
    /**
     * いま続いている日数。今日が未記入でも、昨日まで続いていればその日数を返す
     * (朝のうちに 0 日へ戻って見えるのを避ける)。未来の日付は数えない。
     */
    fun current(dates: Collection<LocalDate>, today: LocalDate): Int {
        val set = dates.filterTo(HashSet()) { !it.isAfter(today) }
        var day = if (today in set) today else today.minusDays(1)
        var count = 0
        while (day in set) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun longest(dates: Collection<LocalDate>): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        dates.toSortedSet().forEach { d ->
            run = if (prev?.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** ホームとウィジェットに出す今日の状態。書けなかった日を責める言い方はしない。 */
    fun todayStatus(dates: Collection<LocalDate>, today: LocalDate): String =
        if (today in dates) "今日は記録しました" else "今日はまだ書いていません"
}

data class MonthSummary(
    val month: YearMonth,
    val entryCount: Int,
    /** 気分を付けた記録の件数。 */
    val moodCount: Int,
    val average: Double?,
    /** 日ごとの平均。添字は「日 - 1」。気分の記録が無い日は null。 */
    val daily: List<Double?>,
)

object MoodStats {
    /** 気分を付けていない記録は集計から外す。 */
    fun average(entries: List<JournalEntry>): Double? =
        entries.mapNotNull { Mood.valid(it.moodLevel) }.takeIf { it.isNotEmpty() }?.average()

    /** 1 日に何件あっても、その日の代表は平均にする。 */
    fun dayAverages(entries: List<JournalEntry>): Map<LocalDate, Double> =
        entries.groupBy { it.date }.mapNotNull { (day, list) -> average(list)?.let { day to it } }.toMap()

    /** 平均を色やアイコンの段階(1〜5)に直す。 */
    fun representative(average: Double): Int = average.roundToInt().coerceIn(Mood.MIN, Mood.MAX)

    fun month(entries: List<JournalEntry>, month: YearMonth): MonthSummary {
        val inMonth = entries.filter { YearMonth.from(it.date) == month }
        val byDay = dayAverages(inMonth)
        return MonthSummary(
            month = month,
            entryCount = inMonth.size,
            moodCount = inMonth.count { Mood.valid(it.moodLevel) != null },
            average = average(inMonth),
            daily = (1..month.lengthOfMonth()).map { byDay[month.atDay(it)] },
        )
    }

    /** 1 月〜12 月の平均。記録が無い月は null。 */
    fun monthlyAverages(entries: List<JournalEntry>, year: Int): List<Double?> =
        (1..12).map { m -> average(entries.filter { it.date.year == year && it.date.monthValue == m }) }

    /** 月のまとめの 1 行。数えた結果だけを書き、良し悪しの判断は書かない。 */
    fun monthText(s: MonthSummary): String = when {
        s.entryCount == 0 -> "この月の記録はまだありません"
        s.average == null -> "記録 ${s.entryCount} 件(気分を付けた記録はありません)"
        else -> "記録 ${s.entryCount} 件、気分の平均 ${Format.average(s.average)}(気分あり ${s.moodCount} 件)"
    }
}

enum class Trend { HIGHER, LOWER, SIMILAR }

data class TagInsight(
    val tagId: Long,
    val tagName: String,
    val withCount: Int,
    val withAverage: Double,
    val otherCount: Int,
    val otherAverage: Double,
    val trend: Trend,
) {
    /** 決まった文に数字を当てはめるだけ。本文は読まない。 */
    val text: String
        get() = when (trend) {
            Trend.HIGHER -> "「$tagName」タグがある記録は、気分が良い傾向があります"
            Trend.LOWER -> "「$tagName」タグがある記録は、気分が低めの傾向があります"
            Trend.SIMILAR -> "「$tagName」タグの有無で、気分の平均に大きな差は見られません"
        }

    val detail: String
        get() = "タグあり 平均 ${Format.average(withAverage)}($withCount 件)/ " +
            "タグなし 平均 ${Format.average(otherAverage)}($otherCount 件)"
}

sealed interface InsightResult {
    /** まだ数が足りない。少ない件数から傾向を言い切らないため。 */
    data class Gathering(val ratedCount: Int) : InsightResult {
        val text: String get() = "データが十分に蓄積されたら傾向が表示されます(気分を付けた記録 $ratedCount 件)"
    }

    data class Ready(val insights: List<TagInsight>) : InsightResult
}

object TagInsights {
    /** タグありとタグなしの両方に、これ以上の件数が要る。全体がこれ未満なら何も出さない。 */
    const val MIN_ENTRIES = 5

    /** 平均の差がこれ以上のときだけ「傾向」と書く。 */
    const val MIN_DIFF = 0.5

    fun of(entries: List<JournalEntry>, tags: List<Tag>): InsightResult {
        val rated = entries.filter { Mood.valid(it.moodLevel) != null }
        if (rated.size < MIN_ENTRIES) return InsightResult.Gathering(rated.size)
        val insights = tags.mapNotNull { tag ->
            val (with, other) = rated.partition { tag.id in it.tagIds }
            if (with.size < MIN_ENTRIES || other.size < MIN_ENTRIES) return@mapNotNull null
            val a = with.map { it.moodLevel!! }.average()
            val b = other.map { it.moodLevel!! }.average()
            val trend = when {
                a - b >= MIN_DIFF -> Trend.HIGHER
                b - a >= MIN_DIFF -> Trend.LOWER
                else -> Trend.SIMILAR
            }
            TagInsight(tag.id, tag.name, with.size, a, other.size, b, trend)
        }.sortedByDescending { abs(it.withAverage - it.otherAverage) }
        return if (insights.isEmpty()) InsightResult.Gathering(rated.size) else InsightResult.Ready(insights)
    }
}

data class YearlyReview(
    val year: Int,
    /** その年がまだ終わっていない(今日までの分で集計している)。 */
    val inProgress: Boolean,
    val entryCount: Int,
    val daysWritten: Int,
    val monthlyCounts: List<Int>,
    val monthlyMood: List<Double?>,
    val moodAverage: Double?,
    /** よく使ったタグ(名前と件数)。多い順に 3 つまで。 */
    val topTags: List<Pair<String, Int>>,
    val longestStreak: Int,
)

object YearlyReviews {
    fun of(entries: List<JournalEntry>, tags: List<Tag>, year: Int, today: LocalDate): YearlyReview {
        val inYear = entries.filter { it.date.year == year }
        val names = tags.associate { it.id to it.name }
        val dates = inYear.map { it.date }.toSet()
        return YearlyReview(
            year = year,
            inProgress = year >= today.year,
            entryCount = inYear.size,
            daysWritten = dates.size,
            monthlyCounts = (1..12).map { m -> inYear.count { it.date.monthValue == m } },
            monthlyMood = MoodStats.monthlyAverages(inYear, year),
            moodAverage = MoodStats.average(inYear),
            topTags = Tags.useCounts(inYear).entries
                .mapNotNull { (id, n) -> names[id]?.let { it to n } }
                .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
                .take(3),
            longestStreak = Streak.longest(dates),
        )
    }
}
