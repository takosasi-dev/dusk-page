package io.github.takosasidev.duskpage

import android.view.ViewGroup
import android.os.Build
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.takosasidev.duskpage.data.BackupManager
import io.github.takosasidev.duskpage.data.JournalRepository
import io.github.takosasidev.duskpage.notify.ReminderScheduler
import io.github.takosasidev.duskpage.ui.AppLock
import io.github.takosasidev.duskpage.ui.AppLockGate
import io.github.takosasidev.duskpage.ui.BackupScreen
import io.github.takosasidev.duskpage.ui.CalendarScreen
import io.github.takosasidev.duskpage.ui.DuskPageTheme
import io.github.takosasidev.duskpage.ui.EditorScreen
import io.github.takosasidev.duskpage.ui.HomeScreen
import io.github.takosasidev.duskpage.ui.InsightsScreen
import io.github.takosasidev.duskpage.ui.JournalViewModel
import io.github.takosasidev.duskpage.ui.OnboardingScreen
import io.github.takosasidev.duskpage.ui.SearchScreen
import io.github.takosasidev.duskpage.ui.SettingsScreen
import io.github.takosasidev.duskpage.ui.TagsScreen
import io.github.takosasidev.duskpage.ui.YearlyScreen
import io.github.takosasidev.duskpage.ui.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    /**
     * ショートカット・ウィジェット・通知から渡された Intent。
     * setIntent() は再コンポーズを起こさないので、State として持ち、処理したら null に戻す
     * (アプリが開いている間にウィジェットを押しても進めるように、また二重に進まないように)。
     */
    private val pendingIntent = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 8.1(API 27)までは、OS が画面の最初の入力欄へ勝手にフォーカスを渡し、キーボードが出る。
        // 入れ物の側でフォーカスを受けて、入力欄には押した時だけ渡す
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            findViewById<ViewGroup>(android.R.id.content).apply {
                isFocusable = true
                isFocusableInTouchMode = true
                descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            }
        }
        // 日記の中身が、最近使ったアプリの一覧やスクリーンショットに写らないようにする。
        // 本文の画面だけでなく、一覧やカレンダーにも中身が出るので、全画面に掛ける。
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        pendingIntent.value = intent

        // 起動のときの確かめは IO のスレッドに回し、画面の表示を待たせない。失敗しても起動は妨げない。
        // 画面の作り直し(回転など)では走らせない(書いている途中の写真を孤立として消さないため)。
        if (savedInstanceState == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { BackupManager.clearTemp(applicationContext) }
                runCatching { JournalRepository.get(applicationContext).pruneOrphanPhotos() }
                runCatching { BackupManager.runAutoBackupIfDue(applicationContext) }
                runCatching { ReminderScheduler.sync(applicationContext) }
            }
        }

        setContent {
            val vm: JournalViewModel = viewModel()
            // null は「まだ読めていない」。読めるまで何も出さない
            // (既定値で描くと、ロックが無効の画面や初回の案内が一瞬見えてしまう)。
            val settings = vm.settings.collectAsStateWithLifecycle().value
            val local = vm.local.collectAsStateWithLifecycle().value
            if (settings == null || local == null) return@setContent

            val dark = isDark(settings)
            // 明るさをアプリの設定で固定したとき、時計などの色が端末の設定のままだと読めなくなる。
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            DuskPageTheme(settings, dark) {
                AppLockGate(enabled = settings.appLockEnabled) {
                    if (!local.onboardingCompleted) {
                        val canLock = remember {
                            getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
                        }
                        OnboardingScreen(canLock) { enableLock ->
                            if (enableLock) vm.updateSettings { it.copy(appLockEnabled = true) }
                            vm.updateLocal { it.copy(onboardingCompleted = true) }
                        }
                    } else {
                        val navController = rememberNavController()
                        AppShell(navController, vm)
                        HandleLaunchIntent(navController, pendingIntent.value) { pendingIntent.value = null }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntent.value = intent
    }

    override fun onStart() {
        super.onStart()
        AppLock.onStart()
    }

    override fun onStop() {
        super.onStop()
        AppLock.onStop(isChangingConfigurations)
    }

    companion object {
        /** ショートカット・ウィジェット・通知が行き先を伝える Intent の extra。res/xml/shortcuts.xml と同じ値。 */
        const val EXTRA_DESTINATION = "io.github.takosasidev.duskpage.DESTINATION"
        const val DEST_NEW_ENTRY = "new_entry"
    }
}

private object Routes {
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val TAGS = "tags"
    const val BACKUP = "backup"
    const val YEARLY = "yearly"

    /** 記録を書く・直す。id が -1 なら新しい記録。date は新しい記録の日付(省けば今日)。 */
    const val ENTRY = "entry/{id}?date={date}"
    fun entry(id: Long = -1L, date: LocalDate? = null) = "entry/$id" + (date?.let { "?date=$it" } ?: "")
}

/** 下のナビに出す行き先。ここに無い画面では、ナビを畳む。選んだタブは塗りの記号、ほかは輪郭の記号にする。 */
private enum class TopLevel(val route: String, val label: String, val icon: ImageVector, val outlined: ImageVector) {
    HOME(Routes.HOME, "ホーム", Icons.Filled.Home, Icons.Outlined.Home),
    CALENDAR(Routes.CALENDAR, "カレンダー", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    INSIGHTS(Routes.INSIGHTS, "ふりかえり", Icons.Filled.Insights, Icons.Outlined.Insights),
    SETTINGS(Routes.SETTINGS, "設定", Icons.Filled.Settings, Icons.Outlined.Settings),
}

@Composable
private fun AppShell(navController: NavHostController, vm: JournalViewModel) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val onTopLevel = TopLevel.entries.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(visible = onTopLevel, enter = expandVertically(), exit = shrinkVertically()) {
                NavigationBar {
                    TopLevel.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                // 同じタブの連打と、画面が切り替わる途中に届いた 2 度目の押下を捨てる。
                                if (currentRoute != dest.route && backStackEntry?.isFront() == true) {
                                    navController.navigate(dest.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(if (selected) dest.icon else dest.outlined, contentDescription = null) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // 外側で下のナビの分を空けたうえで、各画面の Scaffold がもう一度同じ分を足さないよう、消費済みと伝える。
        AppNavHost(navController, vm, Modifier.padding(padding).consumeWindowInsets(padding))
    }
}

/** ショートカット・ウィジェット・通知から開かれたときに、新しい記録の画面へ進む。 */
@Composable
private fun HandleLaunchIntent(navController: NavHostController, intent: Intent?, onHandled: () -> Unit) {
    LaunchedEffect(intent) {
        if (intent == null) return@LaunchedEffect
        if (intent.getStringExtra(MainActivity.EXTRA_DESTINATION) == MainActivity.DEST_NEW_ENTRY) {
            navController.navigate(Routes.entry())
        }
        onHandled()
    }
}

/** その画面がまだ前面にいるか。切り替わりが始まった後に届いた 2 度目の押下を捨てるのに使う。 */
private fun NavBackStackEntry.isFront(): Boolean = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

private fun NavHostController.navigateOnce(from: NavBackStackEntry, route: String) {
    if (from.isFront()) navigate(route)
}

/** 戻る。戻り先が無いときは pop しない(バックスタックを空にしない)。 */
private fun NavHostController.backOnce(from: NavBackStackEntry) {
    if (from.isFront() && previousBackStackEntry != null) popBackStack()
}

@Composable
private fun AppNavHost(navController: NavHostController, vm: JournalViewModel, modifier: Modifier = Modifier) {
    // 画面の切り替えは、静かなフェードだけにする。
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = modifier,
        enterTransition = { fadeIn(tween(200)) },
        exitTransition = { fadeOut(tween(150)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { fadeOut(tween(150)) },
    ) {
        composable(Routes.HOME) { entry ->
            HomeScreen(
                vm,
                onOpen = { id -> navController.navigateOnce(entry, Routes.entry(id)) },
                onNew = { navController.navigateOnce(entry, Routes.entry()) },
                onSearch = { navController.navigateOnce(entry, Routes.SEARCH) },
            )
        }
        composable(Routes.CALENDAR) { entry ->
            CalendarScreen(
                vm,
                onOpen = { id -> navController.navigateOnce(entry, Routes.entry(id)) },
                onNewOn = { date -> navController.navigateOnce(entry, Routes.entry(date = date)) },
            )
        }
        composable(Routes.INSIGHTS) { entry ->
            InsightsScreen(vm, onYearly = { navController.navigateOnce(entry, Routes.YEARLY) })
        }
        composable(Routes.SETTINGS) { entry ->
            SettingsScreen(
                vm,
                onTags = { navController.navigateOnce(entry, Routes.TAGS) },
                onBackup = { navController.navigateOnce(entry, Routes.BACKUP) },
            )
        }
        composable(
            route = Routes.ENTRY,
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("date") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val date = entry.arguments?.getString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            EditorScreen(
                entryId = entry.arguments?.getLong("id") ?: -1L,
                initialDate = date ?: LocalDate.now(),
                shared = vm,
                // 保存や削除が終わった合図で閉じる。裏に回っている間に終わっても閉じられるよう、前面かどうかは見ない。
                onDone = {
                    if (navController.currentBackStackEntry == entry && navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    }
                },
            )
        }
        composable(Routes.SEARCH) { entry ->
            SearchScreen(
                vm,
                onOpen = { id -> navController.navigateOnce(entry, Routes.entry(id)) },
                onBack = { navController.backOnce(entry) },
            )
        }
        composable(Routes.TAGS) { entry -> TagsScreen(vm, onBack = { navController.backOnce(entry) }) }
        composable(Routes.BACKUP) { entry -> BackupScreen(vm, onBack = { navController.backOnce(entry) }) }
        composable(Routes.YEARLY) { entry -> YearlyScreen(vm, onBack = { navController.backOnce(entry) }) }
    }
}
