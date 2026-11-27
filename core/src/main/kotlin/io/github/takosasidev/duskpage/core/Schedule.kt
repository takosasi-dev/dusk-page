package io.github.takosasidev.duskpage.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** 日付の変わり目。ウィジェットと画面の「今日」を、日が変わったときに取り直すために使う。 */
object DayChange {
    /** 次の日が始まる時刻。夏時間の切り替えで 0 時が無い日は、その日のいちばん早い時刻になる。 */
    fun nextStart(now: ZonedDateTime): ZonedDateTime = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
}

object ReminderRule {
    val defaultTime: LocalTime = LocalTime.of(21, 0)

    fun parseTime(text: String?): LocalTime? {
        val m = Regex("(\\d{1,2}):(\\d{2})").matchEntire(text?.trim().orEmpty()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
    }

    fun formatTime(hour: Int, minute: Int): String = String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute)

    /** 次に鳴らす時刻。今日の分がもう過ぎていれば明日にする。 */
    fun nextTrigger(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** その日の記録がもうあれば知らせない。 */
    fun shouldNotify(entryDates: Collection<LocalDate>, today: LocalDate): Boolean = today !in entryDates
}

object AutoBackupRule {
    fun isDue(enabled: Boolean, last: Instant?, now: Instant, intervalDays: Int): Boolean {
        if (!enabled) return false
        // 前回が未来になっている(端末の時計が狂っていた)ときは、待たずに取り直す。
        // 待つと、その日時が来るまで自動バックアップが黙って止まる。
        if (last == null || last.isAfter(now)) return true
        return !now.isBefore(last.plus(intervalDays.coerceAtLeast(1).toLong(), ChronoUnit.DAYS))
    }

    /**
     * 残す数を超えた自動バックアップの名前(古い順に消す対象)。
     * 名前に yyyyMMdd-HHmm が入っているので、名前の降順が新しい順になる。手動の分は対象にしない。
     */
    fun victims(names: List<String>, prefix: String, keep: Int): List<String> =
        names.filter { it.startsWith(prefix) && it.endsWith(".zip") }
            .sortedDescending()
            .drop(keep.coerceAtLeast(1))
}
