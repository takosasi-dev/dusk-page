package io.github.takosasidev.duskpage.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.takosasidev.duskpage.core.DayChange
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * 今日の日付。画面に戻るたびに取り直し、開いたまま日が変わったときも変わり目で取り直す
 * (`remember { LocalDate.now() }` のままだと、日をまたいでもカレンダーの「今日」や連続の日数が前の日のまま)。
 * タイムゾーンを変えて戻ったときも、戻った時点で取り直す。
 */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = ZonedDateTime.now()
            // 変わり目ちょうどに起きると前の日のままのことがあるので、1 秒あとに取り直す
            delay(Duration.between(now, DayChange.nextStart(now)).toMillis() + 1_000)
            today = LocalDate.now()
        }
    }
    return today
}
