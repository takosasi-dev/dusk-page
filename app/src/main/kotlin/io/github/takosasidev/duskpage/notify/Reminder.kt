package io.github.takosasidev.duskpage.notify

import android.os.Build
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.takosasidev.duskpage.MainActivity
import io.github.takosasidev.duskpage.R
import io.github.takosasidev.duskpage.core.ReminderRule
import io.github.takosasidev.duskpage.data.JournalRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 書くことを促すリマインダー。AlarmManager で「次の指定時刻」に 1 回だけ鳴るアラームを仕込み、
 * 鳴るたびに [ReminderReceiver] が翌日の分を積み直す。
 * 秒まで正確である必要は無いので、正確なアラームの権限(SCHEDULE_EXACT_ALARM)は求めない。
 */
object ReminderScheduler {
    private const val REQUEST_CODE = 3001

    /** いまの設定に合わせる。有効なら次の時刻に仕込み、無効なら取り消す。起動・再起動・設定の変更のたびに呼ぶ。 */
    suspend fun sync(context: Context) {
        val settings = JournalRepository.get(context).settingsStore.current()
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (!settings.writingReminderEnabled) {
            alarmManager.cancel(pendingIntent(context))
            return
        }
        val time = ReminderRule.parseTime(settings.writingReminderTime) ?: ReminderRule.defaultTime
        val triggerAt = ReminderRule.nextTrigger(LocalDateTime.now(), time)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(context)) }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * アラームが鳴ったとき(と、端末の再起動・時計やタイムゾーンの変更のとき)に呼ばれる。
 * DB を読むので goAsync() で猶予をもらい、IO のスレッドで 1 回だけ処理する。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                // 通知を出すのはアラーム(action なし)のときだけ。システムの知らせのときは仕込み直すだけ
                // (再起動でアラームは消え、タイムゾーンを変えると前の時刻のまま鳴るので、指定の時刻に合わせ直す)。
                if (intent.action == null) {
                    val dates = JournalRepository.get(appContext).entryDates()
                    if (ReminderRule.shouldNotify(dates, LocalDate.now())) notify(appContext)
                }
                ReminderScheduler.sync(appContext)
            }
            pending.finish()
        }
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() で確かめ、失敗も runCatching で受けている
    private fun notify(context: Context) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return

            // チャンネルは Android 8.0(API 26)から。それより前の版には無い
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.reminder_channel),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
            val open = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DEST_NEW_ENTRY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // 書けなかった日を責める言い方はしない。日記の中身も通知には出さない。
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "writing_reminder"
        private const val NOTIFICATION_ID = 3002
    }
}
