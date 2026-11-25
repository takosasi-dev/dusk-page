package io.github.takosasidev.duskpage.widget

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
import io.github.takosasidev.duskpage.core.Streak
import io.github.takosasidev.duskpage.data.JournalRepository
import java.time.LocalDate

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget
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
        // action を付けるのは、全体を押したときの Intent と区別するため(PendingIntent は extras を見比べない)。
        val newEntry = Intent(context, MainActivity::class.java)
            .setAction(ACTION_NEW_ENTRY)
            .putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DEST_NEW_ENTRY)
        provideContent { Body(streak, status, newEntry) }
    }

    /** 記録を保存・削除・取り込みした後に呼ぶ。呼ばないと、次の定期の更新(30 分ごと)まで古いまま。 */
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
