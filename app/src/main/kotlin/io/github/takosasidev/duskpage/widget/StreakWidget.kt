package io.github.takosasidev.duskpage.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
// Intent を直接渡せる actionStartActivity は glance-appwidget の側にある。同じ名前なので別名を付ける。
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityIntent
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.takosasidev.duskpage.MainActivity
import io.github.takosasidev.duskpage.core.DayChange
import io.github.takosasidev.duskpage.core.Streak
import io.github.takosasidev.duskpage.data.JournalRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget

    /** 日が変わったとき(予約したアラーム)と、時計・タイムゾーンを変えたとき(システム)に描き直す。 */
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DAY_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val appContext = context.applicationContext
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    StreakWidget.refresh(appContext)
                    pending.finish()
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    /** 最後のウィジェットが外されたら、日の変わり目の予約も消す。 */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        runCatching { context.getSystemService(AlarmManager::class.java)?.cancel(dayChangeIntent(context)) }
    }
}

private const val ACTION_DAY_CHANGED = "io.github.takosasidev.duskpage.widget.DAY_CHANGED"
private const val DAY_CHANGE_REQUEST = 3101

/** Android 12 以降、正確なアラームの権限なしで頼める幅の最短は 10 分。 */
private const val DAY_CHANGE_WINDOW_MS = 10 * 60 * 1000L

private fun dayChangeIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    DAY_CHANGE_REQUEST,
    Intent(context, StreakWidgetReceiver::class.java).setAction(ACTION_DAY_CHANGED),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/**
 * 次の日の始まりに描き直すよう予約する(定期の更新は 30 分ごとなので、それだけだと日付が変わってから最大 30 分、
 * 前の日の「今日は記録しました」と連続の日数が残る)。正確なアラームの権限(SCHEDULE_EXACT_ALARM)は求めず、
 * 変わり目から 10 分の幅で頼む。画面が消えている間は端末を起こさず(RTC)、次に使い始めたときに届く。
 * 描くたびに予約し直すので、再起動やタイムゾーンの変更の後も次の変わり目に合う。
 */
private fun scheduleDayChange(context: Context) {
    val alarm = context.getSystemService(AlarmManager::class.java) ?: return
    // 変わり目ちょうどだと前の日のまま描くことがあるので、1 秒あとにする
    val at = DayChange.nextStart(ZonedDateTime.now()).toInstant().toEpochMilli() + 1_000
    runCatching { alarm.setWindow(AlarmManager.RTC, at, DAY_CHANGE_WINDOW_MS, dayChangeIntent(context)) }
}

/**
 * ホーム画面のウィジェット。出すのは連続の日数と「今日書いたか」だけで、日記の中身は出さない
 * (ホーム画面は鍵の外なので)。全体を押すとアプリが開き、「書く」は新しい記録の画面へ進む。
 */
object StreakWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // provideContent は戻ってこないので、DB はその前に読み、例外も受ける
        // (ここで投げると、ホーム画面に「読み込めません」と出る)。
        val today = LocalDate.now()
        val dates = runCatching { JournalRepository.get(context).entryDates() }.getOrNull()
        val streak = dates?.let { Streak.current(it, today).toString() } ?: "-"
        val status = dates?.let { Streak.todayStatus(it, today) } ?: "-"
        scheduleDayChange(context)
        // action を付けるのは、全体を押したときの Intent と区別するため(PendingIntent は extras を見比べない)。
        val newEntry = Intent(context, MainActivity::class.java)
            .setAction(ACTION_NEW_ENTRY)
            .putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DEST_NEW_ENTRY)
        provideContent { Body(streak, status, newEntry) }
    }

    /** 記録を保存・削除・取り込みした後と、日が変わったときに呼ぶ。呼ばないと、次の定期の更新(30 分ごと)まで古いまま。 */
    suspend fun refresh(context: Context) {
        runCatching { updateAll(context) }
    }
}

private const val ACTION_NEW_ENTRY = "io.github.takosasidev.duskpage.widget.NEW_ENTRY"

@Composable
private fun Body(streak: String, status: String, newEntry: Intent) {
    GlanceTheme {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "連続 $streak 日",
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = status,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
            Text(
                text = "書く",
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .background(GlanceTheme.colors.primary)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clickable(actionStartActivityIntent(newEntry)),
            )
        }
    }
}
