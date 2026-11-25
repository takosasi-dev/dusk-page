@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.takosasidev.duskpage.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.DarkMode
import io.github.takosasidev.duskpage.core.FontSize
import io.github.takosasidev.duskpage.core.LineSpacing
import io.github.takosasidev.duskpage.core.ReminderRule
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.core.Tags
import io.github.takosasidev.duskpage.core.ThemeColorMode

/** 選択肢を横に並べたチップ。選んだ物にはチェックの印が付く(色だけで示さない)。 */
@Composable
private fun <T> ChoiceRow(title: String, options: List<T>, current: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == current,
                    onClick = { onSelect(option) },
                    label = { Text(label(option)) },
                    leadingIcon = {
                        if (option == current) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
            }
        }
    }
}

/** 行の全体を押せるスイッチ。説明を必ず 1 行添える。 */
@Composable
fun SwitchRow(title: String, description: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun NavRow(title: String, description: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/** 色の丸の並び。選んだ色には枠とチェックの印が付く。 */
@Composable
private fun ColorRow(colors: List<Pair<String, Color>>, selected: Color?, onSelect: (Color) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.forEach { (name, color) ->
            val isSelected = color == selected
            Box(
                Modifier
                    .size(48.dp)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(color) })
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                // 選んでいない色にも名前を付けて、読み上げで区別できるようにする。
                Icon(
                    Icons.Filled.Check,
                    contentDescription = name,
                    tint = if (isSelected) Color.White else Color.Transparent,
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: JournalViewModel, onTags: () -> Unit, onBackup: () -> Unit) {
    val settings = vm.settings.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val canLock = remember(context) { context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }

    // 通知の許可は、リマインダーを有効にした時にだけ求める(使わない人には聞かない)。
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) notice = "通知が許可されていないため、リマインダーは表示されません。端末の設定でこのアプリの通知を許可してください。"
    }

    Scaffold(topBar = { TopAppBar(title = { Text("設定") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("表示")
            ChoiceRow(
                "本文の字の大きさ", FontSize.entries, settings.fontSize,
                label = { when (it) { FontSize.SMALL -> "小"; FontSize.MEDIUM -> "中"; FontSize.LARGE -> "大" } },
            ) { v -> vm.updateSettings { it.copy(fontSize = v) } }
            ChoiceRow(
                "本文の行間", LineSpacing.entries, settings.lineSpacing,
                label = { when (it) { LineSpacing.COMPACT -> "狭い"; LineSpacing.NORMAL -> "ふつう"; LineSpacing.RELAXED -> "広い" } },
            ) { v -> vm.updateSettings { it.copy(lineSpacing = v) } }
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                Text(
                    "本文の見え方の見本です。\n字の大きさと行間を、読みやすいように選べます。",
                    style = MaterialTheme.typography.bodyLarge.merge(bodyTextStyle(settings)),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
            ChoiceRow(
                "明るさ", DarkMode.entries, settings.darkMode,
                label = { when (it) { DarkMode.SYSTEM -> "端末に合わせる"; DarkMode.LIGHT -> "ライト"; DarkMode.DARK -> "ダーク" } },
            ) { v -> vm.updateSettings { it.copy(darkMode = v) } }
            ChoiceRow(
                "テーマの色", ThemeColorMode.entries, settings.themeColorMode,
                label = { when (it) { ThemeColorMode.DYNAMIC -> "壁紙に合わせる"; ThemeColorMode.MANUAL -> "色を選ぶ" } },
            ) { v -> vm.updateSettings { it.copy(themeColorMode = v) } }
            if (settings.themeColorMode == ThemeColorMode.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                Text(
                    "この端末(Android 11 以前)は壁紙の色を使えないため、下の色になります。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settings.themeColorMode == ThemeColorMode.MANUAL || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                ColorRow(
                    ManualThemeColors,
                    selected = settings.manualThemeColor?.let { Color(it) } ?: ManualThemeColors.first().second,
                ) { c -> vm.updateSettings { it.copy(manualThemeColor = c.toArgb()) } }
            }

            SectionTitle("書く")
            SwitchRow("書く事に迷ったときの質問", "新しい記録を書く画面に、質問を 1 つ出します", settings.promptEnabled) { on ->
                vm.updateSettings { it.copy(promptEnabled = on) }
            }
            SwitchRow(
                "書くことを促す通知",
                "決めた時刻に 1 回だけ知らせます。その日の記録がもうあれば出しません",
                settings.writingReminderEnabled,
            ) { on ->
                if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
                vm.updateSettings {
                    it.copy(
                        writingReminderEnabled = on,
                        writingReminderTime = it.writingReminderTime
                            ?: ReminderRule.formatTime(ReminderRule.defaultTime.hour, ReminderRule.defaultTime.minute),
                    )
                }
            }
            if (settings.writingReminderEnabled) {
                val time = ReminderRule.parseTime(settings.writingReminderTime) ?: ReminderRule.defaultTime
                NavRow("通知の時刻", ReminderRule.formatTime(time.hour, time.minute) + "(おおよその時刻。数分ずれることがあります)") {
                    showTime = true
                }
            }

            SectionTitle("安全")
            SwitchRow(
                "アプリロック",
                if (canLock) {
                    "アプリを開くときに、端末の認証(指紋・顔・PIN など)を求めます"
                } else {
                    "端末に画面ロックが設定されていないため使えません。端末の設定で画面ロックを設定してください"
                },
                settings.appLockEnabled,
                enabled = canLock || settings.appLockEnabled,
            ) { on -> vm.updateSettings { it.copy(appLockEnabled = on) } }
            Text(
                "画面の内容は、アプリの切り替え画面やスクリーンショットに写らないようにしています。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("データ")
            NavRow("タグの管理", "タグの名前と色を変える・消す", onTags)
            NavRow("バックアップ", "zip への書き出し・取り込み・自動バックアップ", onBackup)
            Text(
                "日記はこの端末の中にだけ保存され、通信は一切しません。端末の故障や機種変更に備えて、バックアップをおすすめします。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showTime) {
        val initial = ReminderRule.parseTime(settings.writingReminderTime) ?: ReminderRule.defaultTime
        val pickerState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text("通知の時刻") },
            text = { TimeInput(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = ReminderRule.formatTime(pickerState.hour, pickerState.minute)
                        vm.updateSettings { it.copy(writingReminderTime = text) }
                        showTime = false
                    },
                ) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("キャンセル") } },
        )
    }

    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } },
        )
    }
}

/** タグの管理。作る・名前と色を変える・消す。 */
@Composable
fun TagsScreen(vm: JournalViewModel, onBack: () -> Unit) {
    val tags by vm.tags.collectAsStateWithLifecycle()
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val counts = remember(entries) { Tags.useCounts(entries) }
    var editing by remember { mutableStateOf<Tag?>(null) }
    var deleting by remember { mutableStateOf<Tag?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("タグの管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Tag(0L, "", Tags.palette[tags.size % Tags.palette.size]) }) {
                Icon(Icons.Filled.Add, contentDescription = "タグを作る")
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (tags.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "タグはまだありません。右下のボタンか、記録を書く画面から作れます。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            items(tags, key = { it.id }) { tag ->
                ListItem(
                    headlineContent = { Text(tag.name) },
                    supportingContent = { Text("${counts[tag.id] ?: 0} 件の記録で使用") },
                    leadingContent = { Box(Modifier.size(20.dp).clip(CircleShape).background(Color(tag.colorArgb))) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { editing = tag }) { Icon(Icons.Filled.Edit, contentDescription = "名前と色を変える") }
                            IconButton(onClick = { deleting = tag }) { Icon(Icons.Filled.Delete, contentDescription = "タグを消す") }
                        }
                    },
                )
            }
        }
    }

    editing?.let { target ->
        var name by remember(target) { mutableStateOf(target.name) }
        var color by remember(target) { mutableStateOf(Color(target.colorArgb)) }
        val clean = Tags.normalizeName(name)
        val duplicate = Tags.findByName(tags, clean)?.takeIf { it.id != target.id } != null
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (target.id == 0L) "タグを作る" else "タグを変える") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(Tags.MAX_NAME) },
                        label = { Text("名前") },
                        singleLine = true,
                        isError = duplicate,
                        supportingText = { if (duplicate) Text("同じ名前のタグがあります") },
                    )
                    ColorRow(Tags.palette.mapIndexed { i, argb -> "色 ${i + 1}" to Color(argb) }, color) { color = it }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = clean.isNotEmpty() && !duplicate,
                    onClick = {
                        if (target.id == 0L) vm.addTag(clean, color.toArgb()) else vm.updateTag(target.copy(name = clean, colorArgb = color.toArgb()))
                        editing = null
                    },
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("キャンセル") } },
        )
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("「${target.name}」を消しますか?") },
            text = { Text("このタグを付けた記録からも外れます。記録そのものは消えません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteTag(target.id)
                        deleting = null
                    },
                ) { Text("消す") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("キャンセル") } },
        )
    }
}

/**
 * 初回の案内。日記は人に見られたくない物なので、最初にアプリロックをすすめる。
 * ただし強制はしない(始めるまでの手間が増えると、書くこと自体が続かなくなる)。
 */
@Composable
fun OnboardingScreen(canLock: Boolean, onFinish: (enableLock: Boolean) -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("DuskPage", style = MaterialTheme.typography.headlineLarge)
            Text(
                "一日の終わりに、少しだけ書き残すための日記です。\n書いた内容はこの端末の中にだけ保存され、通信は一切しません。",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Text("アプリロックをおすすめします", style = MaterialTheme.typography.titleMedium)
            Text(
                if (canLock) {
                    "有効にすると、アプリを開くときに端末の認証(指紋・顔・PIN など)を求めます。後から設定でいつでも変えられます。"
                } else {
                    "この端末には画面ロックが設定されていないため、いまは使えません。端末の設定で画面ロックを設定すると、このアプリの設定から有効にできます。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (canLock) Button(onClick = { onFinish(true) }) { Text("ロックを有効にして始める") }
            TextButton(onClick = { onFinish(false) }) { Text(if (canLock) "ロックなしで始める" else "始める") }
        }
    }
}
