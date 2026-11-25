package io.github.takosasidev.duskpage.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.DarkMode
import io.github.takosasidev.duskpage.core.FontSize
import io.github.takosasidev.duskpage.core.LineSpacing
import io.github.takosasidev.duskpage.core.ThemeColorMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

/**
 * この端末だけの状態。バックアップに入れず、取り込みでも上書きしない。
 * (保存先のフォルダの許可は端末ごと。パスワードを平文の zip に入れるわけにもいかない)
 */
data class LocalState(
    val backupTreeUri: String? = null,
    /** 自動バックアップの zip に掛けるパスワード。空なら暗号化しない。 */
    val autoBackupPassword: String? = null,
    val onboardingCompleted: Boolean = false,
    val lastAutoBackupError: String? = null,
)

/**
 * 設定は Room ではなく DataStore に置く。1 件だけのために Room のマイグレーションを背負わずに済み、
 * キーが増えても既定値に落ちるだけで済むため。
 */
class SettingsStore(private val context: Context) {

    private object Keys {
        val reminderEnabled = booleanPreferencesKey("writingReminderEnabled")
        val reminderTime = stringPreferencesKey("writingReminderTime")
        val fontSize = stringPreferencesKey("fontSize")
        val lineSpacing = stringPreferencesKey("lineSpacing")
        val themeColorMode = stringPreferencesKey("themeColorMode")
        val manualThemeColor = intPreferencesKey("manualThemeColor")
        val darkMode = stringPreferencesKey("darkModeMode")
        val autoBackupEnabled = booleanPreferencesKey("autoBackupEnabled")
        val autoBackupIntervalDays = intPreferencesKey("autoBackupIntervalDays")
        val autoBackupKeepCount = intPreferencesKey("autoBackupKeepCount")
        val lastAutoBackupAt = longPreferencesKey("lastAutoBackupAt")
        val appLockEnabled = booleanPreferencesKey("appLockEnabled")
        val promptEnabled = booleanPreferencesKey("promptEnabled")

        val backupTreeUri = stringPreferencesKey("backupTreeUri")
        val autoBackupPassword = stringPreferencesKey("autoBackupPassword")
        val onboardingCompleted = booleanPreferencesKey("onboardingCompleted")
        val lastAutoBackupError = stringPreferencesKey("lastAutoBackupError")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }
    val local: Flow<LocalState> = context.dataStore.data.map { it.toLocal() }

    suspend fun current(): AppSettings = settings.first()
    suspend fun currentLocal(): LocalState = local.first()

    suspend fun update(block: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p -> p.write(block(p.toSettings())) }
    }

    suspend fun updateLocal(block: (LocalState) -> LocalState) {
        context.dataStore.edit { p ->
            val s = block(p.toLocal())
            p.putOrRemove(Keys.backupTreeUri, s.backupTreeUri)
            p.putOrRemove(Keys.autoBackupPassword, s.autoBackupPassword?.ifEmpty { null })
            p[Keys.onboardingCompleted] = s.onboardingCompleted
            p.putOrRemove(Keys.lastAutoBackupError, s.lastAutoBackupError)
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            writingReminderEnabled = this[Keys.reminderEnabled] ?: d.writingReminderEnabled,
            writingReminderTime = this[Keys.reminderTime],
            fontSize = FontSize.entries.firstOrNull { it.name == this[Keys.fontSize] } ?: d.fontSize,
            lineSpacing = LineSpacing.entries.firstOrNull { it.name == this[Keys.lineSpacing] } ?: d.lineSpacing,
            themeColorMode = ThemeColorMode.entries.firstOrNull { it.name == this[Keys.themeColorMode] }
                ?: d.themeColorMode,
            manualThemeColor = this[Keys.manualThemeColor],
            darkMode = DarkMode.entries.firstOrNull { it.name == this[Keys.darkMode] } ?: d.darkMode,
            autoBackupEnabled = this[Keys.autoBackupEnabled] ?: d.autoBackupEnabled,
            autoBackupIntervalDays = this[Keys.autoBackupIntervalDays] ?: d.autoBackupIntervalDays,
            autoBackupKeepCount = this[Keys.autoBackupKeepCount] ?: d.autoBackupKeepCount,
            lastAutoBackupAt = this[Keys.lastAutoBackupAt]?.let(Instant::ofEpochMilli),
            appLockEnabled = this[Keys.appLockEnabled] ?: d.appLockEnabled,
            promptEnabled = this[Keys.promptEnabled] ?: d.promptEnabled,
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.reminderEnabled] = s.writingReminderEnabled
        putOrRemove(Keys.reminderTime, s.writingReminderTime)
        this[Keys.fontSize] = s.fontSize.name
        this[Keys.lineSpacing] = s.lineSpacing.name
        this[Keys.themeColorMode] = s.themeColorMode.name
        putOrRemove(Keys.manualThemeColor, s.manualThemeColor)
        this[Keys.darkMode] = s.darkMode.name
        this[Keys.autoBackupEnabled] = s.autoBackupEnabled
        this[Keys.autoBackupIntervalDays] = s.autoBackupIntervalDays
        this[Keys.autoBackupKeepCount] = s.autoBackupKeepCount
        putOrRemove(Keys.lastAutoBackupAt, s.lastAutoBackupAt?.toEpochMilli())
        this[Keys.appLockEnabled] = s.appLockEnabled
        this[Keys.promptEnabled] = s.promptEnabled
    }

    private fun Preferences.toLocal() = LocalState(
        backupTreeUri = this[Keys.backupTreeUri],
        autoBackupPassword = this[Keys.autoBackupPassword],
        onboardingCompleted = this[Keys.onboardingCompleted] ?: false,
        lastAutoBackupError = this[Keys.lastAutoBackupError],
    )

    private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }
}
