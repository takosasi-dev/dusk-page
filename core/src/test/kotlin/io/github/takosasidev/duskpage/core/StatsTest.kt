package io.github.takosasidev.duskpage.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatsTest {
    private val today = LocalDate.of(2026, 11, 25)
    private var nextId = 1L

    private fun entry(date: LocalDate, mood: Int? = null, tags: List<Long> = emptyList()) =
        JournalEntry(id = nextId++, date = date, body = "x", moodLevel = mood, tagIds = tags)

    // ---- 連続日数 ----

    @Test
    fun 三日続けて書くと3日() {
        val dates = listOf(today, today.minusDays(1), today.minusDays(2))
        assertEquals(3, Streak.current(dates, today))
    }

    @Test
    fun 今日が未記入でも昨日まで続いていれば途切れない() {
        val dates = listOf(today.minusDays(1), today.minusDays(2))
        assertEquals(2, Streak.current(dates, today))
    }

    @Test
    fun 一日あくと数え直す() {
        assertEquals(0, Streak.current(listOf(today.minusDays(2), today.minusDays(3)), today))
        assertEquals(1, Streak.current(listOf(today, today.minusDays(2)), today))
        assertEquals(0, Streak.current(emptyList(), today))
    }

    @Test
    fun 同じ日の複数件は1日_未来の日付は数えない() {
        assertEquals(1, Streak.current(listOf(today, today, today), today))
        assertEquals(1, Streak.current(listOf(today, today.plusDays(1), today.plusDays(2)), today))
    }

    @Test
    fun いちばん長い連続() {
        val d = LocalDate.of(2026, 1, 1)
        assertEquals(3, Streak.longest(listOf(d, d.plusDays(1), d.plusDays(2), d.plusDays(5), d.plusDays(6))))
        assertEquals(0, Streak.longest(emptyList()))
    }

    @Test
    fun 今日の状態の文() {
        assertEquals("今日は記録しました", Streak.todayStatus(listOf(today), today))
        assertEquals("今日はまだ書いていません", Streak.todayStatus(listOf(today.minusDays(1)), today))
    }

    // ---- 気分の集計 ----

    @Test
    fun 気分を付けていない記録は平均から外す() {
        val list = listOf(entry(today, 4), entry(today, null), entry(today, 2))
        assertEquals(3.0, MoodStats.average(list))
        assertNull(MoodStats.average(listOf(entry(today, null))))
    }

    @Test
    fun 同じ日に複数あれば_その日の代表は平均() {
        val list = listOf(entry(today, 5), entry(today, 4), entry(today.minusDays(1), null))
        val byDay = MoodStats.dayAverages(list)
        assertEquals(setOf(today), byDay.keys)
        assertEquals(4.5, byDay[today])
        assertEquals(5, MoodStats.representative(4.5))
        assertEquals(4, MoodStats.representative(4.4))
    }

    @Test
    fun 月の集計は日ごとの平均を持つ() {
        val nov = YearMonth.of(2026, 11)
        val list = listOf(
            entry(LocalDate.of(2026, 11, 1), 4),
            entry(LocalDate.of(2026, 11, 3), 2),
            entry(LocalDate.of(2026, 11, 3), null),
            entry(LocalDate.of(2026, 10, 31), 1),
        )
        val s = MoodStats.month(list, nov)
        assertEquals(3, s.entryCount)
        assertEquals(2, s.moodCount)
        assertEquals(3.0, s.average)
        assertEquals(30, s.daily.size)
        assertEquals(4.0, s.daily[0])
        assertNull(s.daily[1])
        assertEquals(2.0, s.daily[2])
        assertEquals("記録 3 件、気分の平均 3.0(気分あり 2 件)", MoodStats.monthText(s))
    }

    @Test
    fun 記録が無い月と_気分が無い月の文() {
        val nov = YearMonth.of(2026, 11)
        assertEquals("この月の記録はまだありません", MoodStats.monthText(MoodStats.month(emptyList(), nov)))
        val s = MoodStats.month(listOf(entry(LocalDate.of(2026, 11, 2), null)), nov)
        assertEquals("記録 1 件(気分を付けた記録はありません)", MoodStats.monthText(s))
    }

    // ---- タグ別の傾向 ----

    private val exercise = Tag(1, "運動", 0)
    private val work = Tag(2, "仕事", 0)

    @Test
    fun 件数が足りなければ傾向を出さない() {
        val list = (1..4).map { entry(today, 5, listOf(1)) }
        val r = TagInsights.of(list, listOf(exercise))
        assertIs<InsightResult.Gathering>(r)
        assertEquals(4, r.ratedCount)
        assertTrue(r.text.startsWith("データが十分に蓄積されたら傾向が表示されます"))
    }

    @Test
    fun 全体は足りても_片方が足りないタグは出さない() {
        val list = (1..6).map { entry(today, 5, listOf(1)) } + (1..4).map { entry(today, 1) }
        assertIs<InsightResult.Gathering>(TagInsights.of(list, listOf(exercise)))
    }

    @Test
    fun タグありの平均がはっきり高ければ_良い傾向と書く() {
        val list = (1..5).map { entry(today, 5, listOf(1)) } + (1..5).map { entry(today, 3) }
        val r = TagInsights.of(list, listOf(exercise))
        assertIs<InsightResult.Ready>(r)
        val i = r.insights.single()
        assertEquals(Trend.HIGHER, i.trend)
        assertEquals("「運動」タグがある記録は、気分が良い傾向があります", i.text)
        assertEquals("タグあり 平均 5.0(5 件)/ タグなし 平均 3.0(5 件)", i.detail)
    }

    @Test
    fun 低い場合と_差が小さい場合() {
        val low = (1..5).map { entry(today, 2, listOf(2)) } + (1..5).map { entry(today, 4) }
        assertEquals(Trend.LOWER, (TagInsights.of(low, listOf(work)) as InsightResult.Ready).insights.single().trend)
        val same = (1..5).map { entry(today, 3, listOf(2)) } + (1..4).map { entry(today, 3) } + entry(today, 4)
        assertEquals(Trend.SIMILAR, (TagInsights.of(same, listOf(work)) as InsightResult.Ready).insights.single().trend)
    }

    @Test
    fun 気分を付けていない記録は傾向の件数に入れない() {
        val list = (1..5).map { entry(today, null, listOf(1)) } + (1..5).map { entry(today, 3) }
        assertIs<InsightResult.Gathering>(TagInsights.of(list, listOf(exercise)))
    }

    // ---- 年間 ----

    @Test
    fun 年間のふりかえりは件数と月別とタグを数える() {
        val list = listOf(
            entry(LocalDate.of(2026, 1, 1), 4, listOf(1)),
            entry(LocalDate.of(2026, 1, 2), 2, listOf(1, 2)),
            entry(LocalDate.of(2026, 1, 2), null, listOf(9)),
            entry(LocalDate.of(2026, 3, 10), 5),
            entry(LocalDate.of(2025, 12, 31), 1, listOf(2)),
        )
        val r = YearlyReviews.of(list, listOf(exercise, work), 2026, today)
        assertTrue(r.inProgress)
        assertEquals(4, r.entryCount)
        assertEquals(3, r.daysWritten)
        assertEquals(3, r.monthlyCounts[0])
        assertEquals(1, r.monthlyCounts[2])
        assertEquals(3.0, r.monthlyMood[0])
        assertNull(r.monthlyMood[1])
        assertEquals(listOf("運動" to 2, "仕事" to 1), r.topTags)
        assertEquals(2, r.longestStreak)
        assertFalse(YearlyReviews.of(list, emptyList(), 2025, today).inProgress)
    }

    // ---- 質問集 ----

    @Test
    fun 質問の_ID_は重ならない() {
        assertEquals(Prompts.all.size, Prompts.all.map { it.id }.toSet().size)
        assertTrue(Prompts.all.all { it.text.isNotBlank() && it.category.isNotBlank() })
    }

    @Test
    fun 同じ日は同じ質問で_次へ送ると変わり_一周して戻る() {
        assertEquals(Prompts.pick(today), Prompts.pick(today))
        assertNotEquals(Prompts.pick(today), Prompts.pick(today, 1))
        assertEquals(Prompts.pick(today), Prompts.pick(today, Prompts.all.size))
        assertEquals(Prompts.pick(today), Prompts.byId(Prompts.pick(today).id))
        assertNull(Prompts.byId(null))
        // 1970 年より前の日付でも範囲の外に出ない
        Prompts.pick(LocalDate.of(1960, 1, 1), -5)
    }

    // ---- リマインダーと自動バックアップ ----

    @Test
    fun 時刻は_HH_mm_だけを読む() {
        assertEquals(LocalTime.of(21, 5), ReminderRule.parseTime("21:05"))
        assertEquals(LocalTime.of(7, 0), ReminderRule.parseTime(" 7:00 "))
        assertNull(ReminderRule.parseTime("24:00"))
        assertNull(ReminderRule.parseTime("12:60"))
        assertNull(ReminderRule.parseTime("abc"))
        assertNull(ReminderRule.parseTime(null))
        assertEquals("07:05", ReminderRule.formatTime(7, 5))
    }

    @Test
    fun 次に鳴らす時刻は_過ぎていれば明日() {
        val time = LocalTime.of(21, 0)
        assertEquals(
            LocalDateTime.of(2026, 11, 25, 21, 0),
            ReminderRule.nextTrigger(LocalDateTime.of(2026, 11, 25, 20, 59), time),
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 26, 21, 0),
            ReminderRule.nextTrigger(LocalDateTime.of(2026, 11, 25, 21, 0), time),
        )
    }

    @Test
    fun 今日の記録があれば知らせない() {
        assertFalse(ReminderRule.shouldNotify(listOf(today), today))
        assertTrue(ReminderRule.shouldNotify(listOf(today.minusDays(1)), today))
    }

    @Test
    fun 自動バックアップは間隔が過ぎたら行う() {
        val now = Instant.parse("2026-11-25T00:00:00Z")
        assertFalse(AutoBackupRule.isDue(false, null, now, 7))
        assertTrue(AutoBackupRule.isDue(true, null, now, 7))
        assertFalse(AutoBackupRule.isDue(true, Instant.parse("2026-11-18T00:00:01Z"), now, 7))
        assertTrue(AutoBackupRule.isDue(true, Instant.parse("2026-11-18T00:00:00Z"), now, 7))
        // 間隔が 0 以下でも毎回は走らせない(1 日として扱う)
        assertFalse(AutoBackupRule.isDue(true, Instant.parse("2026-11-24T12:00:00Z"), now, 0))
    }

    @Test
    fun 前回の自動バックアップが未来の日時なら_待たずに行う() {
        val now = Instant.parse("2026-11-25T00:00:00Z")
        assertTrue(AutoBackupRule.isDue(true, Instant.parse("2036-01-01T00:00:00Z"), now, 7))
        assertFalse(AutoBackupRule.isDue(false, Instant.parse("2036-01-01T00:00:00Z"), now, 7))
    }

    @Test
    fun 次の日の始まりは_その場所の0時() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(
            ZonedDateTime.of(2026, 11, 28, 0, 0, 0, 0, tokyo),
            DayChange.nextStart(ZonedDateTime.of(2026, 11, 27, 23, 59, 30, 0, tokyo)),
        )
        // ちょうど 0 時なら、その次の日
        assertEquals(
            ZonedDateTime.of(2026, 11, 29, 0, 0, 0, 0, tokyo),
            DayChange.nextStart(ZonedDateTime.of(2026, 11, 28, 0, 0, 0, 0, tokyo)),
        )
        // 同じ瞬間でも、タイムゾーンを変えれば変わり目も変わる
        val at = Instant.parse("2026-11-27T15:30:00Z")
        assertEquals(Instant.parse("2026-11-28T15:00:00Z"), DayChange.nextStart(at.atZone(tokyo)).toInstant())
        assertEquals(Instant.parse("2026-11-28T00:00:00Z"), DayChange.nextStart(at.atZone(ZoneOffset.UTC)).toInstant())
        // 0 時が無い日(サンパウロ 2018-11-04 は 0 時に夏時間が始まり、1 時から)
        val sp = ZoneId.of("America/Sao_Paulo")
        val next = DayChange.nextStart(ZonedDateTime.of(2018, 11, 3, 22, 0, 0, 0, sp))
        assertEquals(LocalDate.of(2018, 11, 4), next.toLocalDate())
        assertEquals(LocalTime.of(1, 0), next.toLocalTime())
    }

    @Test
    fun 残す数を超えた古い自動バックアップだけを選ぶ() {
        val names = listOf(
            "duskpage-auto-20261101-0900.zip",
            "duskpage-auto-20261120-0900.zip",
            "duskpage-auto-20261110-0900.zip",
            "duskpage-backup-20260101-0900.zip",
            "duskpage-auto-memo.txt",
        )
        assertEquals(
            listOf("duskpage-auto-20261101-0900.zip"),
            AutoBackupRule.victims(names, "duskpage-auto-", 2),
        )
        assertEquals(emptyList(), AutoBackupRule.victims(names, "duskpage-auto-", 5))
        // 0 を渡されても全部は消さない
        assertEquals(2, AutoBackupRule.victims(names, "duskpage-auto-", 0).size)
    }
}
