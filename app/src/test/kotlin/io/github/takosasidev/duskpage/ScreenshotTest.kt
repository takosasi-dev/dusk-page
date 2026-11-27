package io.github.takosasidev.duskpage

import android.app.Application
import android.app.KeyguardManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.DarkMode
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.core.ThemeColorMode
import io.github.takosasidev.duskpage.data.JournalRepository
import io.github.takosasidev.duskpage.data.PhotoStore
import io.github.takosasidev.duskpage.ui.BackupScreen
import io.github.takosasidev.duskpage.ui.CalendarScreen
import io.github.takosasidev.duskpage.ui.DuskPageTheme
import io.github.takosasidev.duskpage.ui.EditorScreen
import io.github.takosasidev.duskpage.ui.HomeScreen
import io.github.takosasidev.duskpage.ui.InsightsScreen
import io.github.takosasidev.duskpage.ui.JournalViewModel
import io.github.takosasidev.duskpage.ui.ManualThemeColors
import io.github.takosasidev.duskpage.ui.OnboardingScreen
import io.github.takosasidev.duskpage.ui.SearchScreen
import io.github.takosasidev.duskpage.ui.SettingsScreen
import io.github.takosasidev.duskpage.ui.TagsScreen
import io.github.takosasidev.duskpage.ui.YearlyScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * 画面を PC の上で画像にする(端末が無くても見た目を確かめるため)。
 * `gradlew testDebugUnitTest -Pshots` のときだけ app/build/outputs/roborazzi/ に PNG を書く。
 * 画像は比べない(合否を見ない)。見るのは人。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class ScreenshotTest {

    // テスト用の空の Activity を、マニフェストに書かずに登録する(debug の APK に物を足さないため)
    @get:Rule(order = 0)
    val registerActivity = object : TestWatcher() {
        override fun starting(description: Description?) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app.packageName, ComponentActivity::class.java.name))
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** 画面ごとに新しい ViewModel の置き場(書く画面の ViewModel を、撮る画面ごとに作り直すため)。 */
    private class FreshOwner(app: Application) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory: ViewModelProvider.Factory =
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
    }

    /** 写真の代わりに、夕暮れの色のグラデーションを JPEG で置く。 */
    private fun fakePhoto(app: Application, name: String, top: Int, bottom: Int) {
        val bitmap = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 360f, top, bottom, Shader.TileMode.CLAMP) })
        File(PhotoStore.dir(app), name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    /** 3 か月ほど書き続けた状態(長い本文・題なし・気分だけ・写真が複数・タグが多い)を入れる。 */
    private fun seed(app: Application, repo: JournalRepository): Long = runBlocking {
        fakePhoto(app, "p1.jpg", 0xFF3B4A7A.toInt(), 0xFFE39A6B.toInt())
        fakePhoto(app, "p2.jpg", 0xFF7FA7B5.toInt(), 0xFF2F3E46.toInt())
        fakePhoto(app, "p3.jpg", 0xFFD9B66A.toInt(), 0xFF6B5080.toInt())
        val palette = io.github.takosasidev.duskpage.core.Tags.palette
        val tags = listOf("仕事", "散歩", "読書", "家族", "料理", "よく眠れた")
            .mapIndexed { i, name -> Tag(id = i + 1L, name = name, colorArgb = palette[i % palette.size]) }
        val today = LocalDate.now()
        val now = Instant.now()
        val long = "仕事帰りに一駅ぶん歩いた。川沿いの道は風が冷たかったけれど、夕焼けが水面に映ってきれいだった。\n\n" +
            "帰ってから、先週から読んでいる本の続きを少しだけ。主人公が古い手紙を見つける場面で、思わず手が止まった。" +
            "自分も昔の手紙をどこかにしまってあった気がする。今度の休みに探してみたい。\n\n" +
            "夕飯は簡単に、鍋にした。白菜がやわらかくて、体が温まった。明日は早めに寝て、朝の時間を少し長く取りたい。"
        val bodies = listOf(
            "朝から雨。会議が長引いたけれど、午後は集中して資料を仕上げられた。",
            "近所のパン屋で新しいパンを買った。くるみが多くて、香ばしかった。",
            "なかなか寝つけなかった。考えごとが多い一日だった。",
            "家族と電話で長く話した。声を聞くと、やっぱり安心する。",
            "図書館で一冊借りてきた。表紙の絵が気に入って、つい手に取った。",
            "少し疲れ気味。早めにお風呂に入って、湯船でぼんやりした。",
        )
        val entries = buildList {
            add(
                JournalEntry(
                    id = 1, date = today, title = "川沿いの夕焼け", body = long, moodLevel = 4,
                    tagIds = listOf(2L, 3L, 5L), photos = listOf("p1.jpg", "p2.jpg", "p3.jpg"), promptUsedId = 1,
                    createdAt = now, updatedAt = now,
                ),
            )
            var id = 2L
            for (d in 1L..88L) {
                if (d % 7 == 3L) continue // 書かなかった日もある
                val date = today.minusDays(d)
                val i = d.toInt()
                val mood = when {
                    d % 11 == 0L -> null
                    else -> listOf(3, 4, 2, 5, 4, 3, 1, 4, 5, 3)[i % 10]
                }
                val tagIds = buildList {
                    if (date.dayOfWeek.value <= 5) add(1L)
                    if (i % 3 == 0) add(2L)
                    if (i % 4 == 1) add(3L)
                    if (i % 5 == 2) add(4L)
                    if (i % 6 == 0) add(5L)
                    if (mood != null && mood >= 4 && i % 2 == 0) add(6L)
                }
                add(
                    JournalEntry(
                        id = id++,
                        date = date,
                        // 題を付けない日・本文の無い(気分だけの)日も混ぜる
                        title = if (i % 3 == 1) null else listOf("雨の会議", "くるみパン", "眠れない夜", "電話", "図書館", "湯船")[i % 6],
                        body = if (d == 5L) "" else bodies[i % bodies.size],
                        moodLevel = mood,
                        tagIds = tagIds,
                        photos = if (d == 2L) listOf("p2.jpg") else emptyList(),
                        createdAt = now.minusSeconds(d * 86_400),
                        updatedAt = now.minusSeconds(d * 86_400),
                    ),
                )
            }
        }
        repo.replaceAll(entries, tags)
        repo.settingsStore.update {
            it.copy(
                themeColorMode = ThemeColorMode.MANUAL,
                manualThemeColor = ManualThemeColors.first().second.toArgb(),
                writingReminderEnabled = true,
                writingReminderTime = "21:30",
                appLockEnabled = true,
                autoBackupEnabled = true,
                lastAutoBackupAt = now.minusSeconds(2 * 86_400),
            )
        }
        repo.settingsStore.updateLocal { it.copy(autoBackupPassword = "") }
        println("SEED entries=${entries.size} tags=${tags.size}")
        1L
    }

    @Test
    fun 画面を撮る() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // 端末に画面ロックがある状態にする(アプリロックの行が「使える」見た目になる)
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        val repo = JournalRepository.get(app)
        val firstId = seed(app, repo)
        val vm = JournalViewModel(app)
        // Robolectric では Room と DataStore の最初の結果が届くのに時間がかかるので、最初から読み始めておく
        vm.viewModelScope.launch { vm.entries.collect {} }
        vm.viewModelScope.launch { vm.tags.collect {} }
        vm.viewModelScope.launch { vm.settings.collect {} }
        vm.viewModelScope.launch { vm.local.collect {} }

        val screens = mapOf<String, @Composable () -> Unit>(
            "home" to { HomeScreen(vm, {}, {}, {}) },
            "entry" to { EditorScreen(firstId, LocalDate.now(), vm) {} },
            "entry-new" to { EditorScreen(-1L, LocalDate.now(), vm) {} },
            "calendar" to { CalendarScreen(vm, {}, {}) },
            "search" to { SearchScreen(vm, {}, {}) },
            "insights" to { InsightsScreen(vm) {} },
            "yearly" to { YearlyScreen(vm) {} },
            "settings" to { SettingsScreen(vm, {}, {}) },
            "tags" to { TagsScreen(vm) {} },
            "backup" to { BackupScreen(vm) {} },
            "onboarding" to { OnboardingScreen(canLock = true) {} },
        )
        // 縦に長い画面は、下まで送った所も撮る
        val tall = setOf("home", "entry", "insights", "settings", "backup", "calendar")

        val indigo = ManualThemeColors.first().second.toArgb()
        var dark by mutableStateOf(false)
        var name by mutableStateOf("")
        var seedColor by mutableStateOf<Int?>(indigo)
        var themeMode by mutableStateOf(ThemeColorMode.MANUAL)
        compose.setContent {
            DuskPageTheme(
                AppSettings(
                    themeColorMode = themeMode,
                    manualThemeColor = seedColor,
                    darkMode = if (dark) DarkMode.DARK else DarkMode.LIGHT,
                ),
                dark,
            ) {
                // key で画面ごとに状態を作り直す(前の画面の remember と ViewModel を持ち越さない)
                key(name, seedColor, themeMode, dark) {
                    val owner = remember { FreshOwner(app) }
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { screens[name]?.invoke() }
                }
            }
        }
        fun shoot(file: String, waitText: String? = null) {
            // Room は別のスレッドで読むので、その画面が使う物が届くまで待つ
            runCatching {
                compose.waitUntil(20_000) {
                    !vm.entries.value.isNullOrEmpty() && vm.tags.value.isNotEmpty() && vm.settings.value != null && vm.local.value != null &&
                        (waitText == null || compose.onAllNodesWithText(waitText).fetchSemanticsNodes().isNotEmpty())
                }
            }.onFailure { println("SHOT $file: 届かない entries=${vm.entries.value?.size} wait=$waitText") }
            compose.mainClock.advanceTimeBy(1_000) // 数字の入れ替わりや写真の読み込みを終わらせる
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/$file.png")
        }
        fun waitFor(n: String) = when (n) {
            "entry" -> "川沿いの夕焼け"
            "entry-new" -> "本文"
            else -> null
        }
        for (n in screens.keys) for (d in listOf(false, true)) {
            dark = d
            name = n
            val suffix = if (d) "dark" else "light"
            shoot("$n-$suffix", waitFor(n))
            if (n in tall) {
                repeat(3) { compose.onRoot().performTouchInput { swipeUp() } }
                shoot("$n-$suffix-bottom")
            }
            if (n == "yearly") {
                repeat(3) {
                    compose.onRoot().performTouchInput { swipeLeft() }
                    compose.mainClock.advanceTimeBy(1_000)
                }
                shoot("$n-$suffix-last")
            }
        }
        // 既定の設定(壁紙の色に合わせる)。Android 12 以上の端末ではこちらの見た目になる
        themeMode = ThemeColorMode.DYNAMIC
        for (n in listOf("home", "entry")) for (d in listOf(false, true)) {
            dark = d
            name = n
            shoot("$n-dynamic-${if (d) "dark" else "light"}", waitFor(n))
        }
        themeMode = ThemeColorMode.MANUAL
        // 色の候補ごとの見え方(気分の色やタグの色とぶつからないか)
        dark = false
        for ((label, c) in listOf("brick" to ManualThemeColors[3].second.toArgb(), "moss" to ManualThemeColors[5].second.toArgb())) {
            seedColor = c
            name = "home"
            shoot("home-$label-light")
            name = "entry"
            shoot("entry-$label-light", waitFor("entry"))
        }
    }
}
