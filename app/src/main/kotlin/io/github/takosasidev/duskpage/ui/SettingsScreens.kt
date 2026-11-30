@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.DarkMode
import io.github.takosasidev.duskpage.core.FontSize
import io.github.takosasidev.duskpage.core.LineSpacing
import io.github.takosasidev.duskpage.core.ReminderRule
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.core.Tags
import io.github.takosasidev.duskpage.core.ThemeColorMode

/** 選択肢を横に並べた区切りのボタン。選んだ物にはチェックの印が付く(色だけで示さない)。 */
@Composable
private fun <T> ChoiceRow(title: String, options: List<T>, current: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == current,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label(option), maxLines = 1) }
            }
        }
    }
}

/** 行の全体を押せるスイッチ。説明を必ず 1 行添える。[icon] があれば行の頭に丸いアイコンを置く。 */
@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) LeadingIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeadingIcon(icon)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar(title = { Text("設定") }, scrollBehavior = scrollBehavior) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
        ) {
            Group(
                "表示",
                {
                    ChoiceRow(
                        "本文の字の大きさ", FontSize.entries, settings.fontSize,
                        label = { when (it) { FontSize.SMALL -> "小"; FontSize.MEDIUM -> "中"; FontSize.LARGE -> "大" } },
                    ) { v -> vm.updateSettings { it.copy(fontSize = v) } }
                    ChoiceRow(
                        "本文の行間", LineSpacing.entries, settings.lineSpacing,
                        label = { when (it) { LineSpacing.COMPACT -> "狭い"; LineSpacing.NORMAL -> "ふつう"; LineSpacing.RELAXED -> "広い" } },
                    ) { v -> vm.updateSettings { it.copy(lineSpacing = v) } }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    ) {
                        Text(
                            "本文の見え方の見本です。\n字の大きさと行間を、読みやすいように選べます。",
                            style = MaterialTheme.typography.bodyLarge.merge(bodyTextStyle(settings)),
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                },
                {
                    ChoiceRow(
                        "明るさ", DarkMode.entries, settings.darkMode,
                        label = { when (it) { DarkMode.SYSTEM -> "端末と同じ"; DarkMode.LIGHT -> "ライト"; DarkMode.DARK -> "ダーク" } },
                    ) { v -> vm.updateSettings { it.copy(darkMode = v) } }
                },
                {
                    ChoiceRow(
                        "テーマの色", ThemeColorMode.entries, settings.themeColorMode,
                        label = { when (it) { ThemeColorMode.DYNAMIC -> "壁紙に合わせる"; ThemeColorMode.MANUAL -> "色を選ぶ" } },
                    ) { v -> vm.updateSettings { it.copy(themeColorMode = v) } }
                    if (settings.themeColorMode == ThemeColorMode.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        Text(
                            "この端末(Android 11 以前)は壁紙の色を使えないため、下の色になります。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    if (settings.themeColorMode == ThemeColorMode.MANUAL || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                            ColorRow(
                                ManualThemeColors,
                                selected = settings.manualThemeColor?.let { Color(it) } ?: ManualThemeColors.first().second,
                            ) { c -> vm.updateSettings { it.copy(manualThemeColor = c.toArgb()) } }
                        }
                    }
                },
            )

            Group(
                "書く",
                listOfNotNull<@Composable ColumnScope.() -> Unit>(
                    {
                        SwitchRow(
                            "書く事に迷ったときの質問",
                            "新しい記録を書く画面に、質問を 1 つ出します",
                            settings.promptEnabled,
                            icon = Icons.Outlined.Lightbulb,
                        ) { on -> vm.updateSettings { it.copy(promptEnabled = on) } }
                    },
                    {
                        SwitchRow(
                            "書くことを促す通知",
                            "決めた時刻に 1 回だけ知らせます。その日の記録がもうあれば出しません",
                            settings.writingReminderEnabled,
                            icon = Icons.Outlined.Notifications,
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
                    },
                    if (settings.writingReminderEnabled) {
                        {
                            val time = ReminderRule.parseTime(settings.writingReminderTime) ?: ReminderRule.defaultTime
                            NavRow(
                                Icons.Outlined.Schedule,
                                "通知の時刻",
                                ReminderRule.formatTime(time.hour, time.minute) + "(おおよその時刻。数分ずれることがあります)",
                            ) { showTime = true }
                        }
                    } else {
                        null
                    },
                ),
            )

            Group("安全", {
                SwitchRow(
                    "アプリロック",
                    if (canLock) {
                        "アプリを開くときに、端末の認証(指紋・顔・PIN など)を求めます"
                    } else {
                        "端末に画面ロックが設定されていないため使えません。端末の設定で画面ロックを設定してください"
                    },
                    settings.appLockEnabled,
                    enabled = canLock || settings.appLockEnabled,
                    icon = Icons.Outlined.Lock,
                ) { on -> vm.updateSettings { it.copy(appLockEnabled = on) } }
            })
            GroupNote("画面の内容は、アプリの切り替え画面やスクリーンショットに写らないようにしています。")

            Group(
                "データ",
                { NavRow(Icons.AutoMirrored.Outlined.Label, "タグの管理", "タグの名前と色を変える・消す", onTags) },
                { NavRow(Icons.Outlined.Backup, "バックアップ", "zip への書き出し・取り込み・自動バックアップ", onBackup) },
            )
            GroupNote("日記はこの端末の中にだけ保存され、通信は一切しません。端末の故障や機種変更に備えて、バックアップをおすすめします。")
        }
    }

    if (showTime) {
        val initial = ReminderRule.parseTime(settings.writingReminderTime) ?: ReminderRule.defaultTime
        val pickerState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            icon = { Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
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
            ExtendedFloatingActionButton(
                onClick = { editing = Tag(0L, "", Tags.palette[tags.size % Tags.palette.size]) },
                // この版の ExtendedFloatingActionButton は text を読み上げから外すので、名前は icon に持たせる
                icon = { Icon(Icons.Filled.Add, contentDescription = "タグを作る") },
                text = { Text("タグを作る") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (tags.isEmpty()) {
                item(key = "empty") {
                    // ホームの空の案内と同じ形(丸い記号の下に、中央そろえの文)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LeadingIcon(Icons.AutoMirrored.Outlined.Label)
                        Text(
                            "タグはまだありません。右下のボタンか、記録を書く画面から作れます。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            itemsIndexed(tags, key = { _, t -> t.id }) { i, tag ->
                val (background, foreground) = tagTones(Color(tag.colorArgb))
                Surface(shape = groupShape(i, tags.size), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    ListItem(
                        headlineContent = { Text(tag.name) },
                        supportingContent = { Text("${counts[tag.id] ?: 0} 件の記録で使用") },
                        leadingContent = {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null, tint = foreground, modifier = Modifier.size(22.dp))
                            }
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { editing = tag }) { Icon(Icons.Outlined.Edit, contentDescription = "名前と色を変える") }
                                IconButton(onClick = { deleting = tag }) { Icon(Icons.Outlined.Delete, contentDescription = "タグを消す") }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }

    editing?.let { target ->
        TagEditDialog(
            target = target,
            tags = tags,
            onSave = { clean, argb ->
                if (target.id == 0L) vm.addTag(clean, argb) else vm.updateTag(target.copy(name = clean, colorArgb = argb))
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    deleting?.let { target ->
        ConfirmDialog(
            icon = Icons.Outlined.Delete,
            title = "「${target.name}」を消しますか?",
            confirmLabel = "消す",
            dismissLabel = "キャンセル",
            destructive = true,
            onConfirm = {
                vm.deleteTag(target.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        ) { Text("このタグを付けた記録からも外れます。記録そのものは消えません。") }
    }
}

/**
 * タグを作る・変えるダイアログ。上に札の見本(選んだ色と名前で、一覧や記録に出る形)、その下に名前、色の順。
 * [onSave] には整えた名前と色を渡す。
 */
@Composable
internal fun TagEditDialog(target: Tag, tags: List<Tag>, onSave: (String, Int) -> Unit, onDismiss: () -> Unit) {
    var name by remember(target) { mutableStateOf(target.name) }
    var color by remember(target) { mutableStateOf(Color(target.colorArgb)) }
    val clean = Tags.normalizeName(name)
    val duplicate = Tags.findByName(tags, clean)?.takeIf { it.id != target.id } != null
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
        title = { Text(if (target.id == 0L) "タグを作る" else "タグを変える") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("見本", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TagLabel(Tag(target.id, clean.ifEmpty { "名前" }, color.toArgb()))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(Tags.MAX_NAME) },
                    label = { Text("名前") },
                    singleLine = true,
                    isError = duplicate,
                    supportingText = { if (duplicate) Text("同じ名前のタグがあります") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("色", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorRow(Tags.palette.mapIndexed { i, argb -> "色 ${i + 1}" to Color(argb) }, color) { color = it }
            }
        },
        confirmButton = {
            TextButton(enabled = clean.isNotEmpty() && !duplicate, onClick = { onSave(clean, color.toArgb()) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/**
 * 初回の案内。日記は人に見られたくない物なので、最初にアプリロックをすすめる。
 * ただし強制はしない(始めるまでの手間が増えると、書くこと自体が続かなくなる)。
 */
@Composable
fun OnboardingScreen(canLock: Boolean, onFinish: (enableLock: Boolean) -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.AutoStories, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text("DuskPage", style = MaterialTheme.typography.displaySmallEmphasized)
            Text(
                "一日の終わりに、少しだけ書き残すための日記です。\n書いた内容はこの端末の中にだけ保存され、通信は一切しません。",
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                textAlign = TextAlign.Center,
            )
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LeadingIcon(Icons.Outlined.Lock)
                    Text("アプリロックをおすすめします", style = MaterialTheme.typography.titleMediumEmphasized)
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
                }
            }
            if (canLock) {
                Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("ロックを有効にして始める") }
            }
            TextButton(onClick = { onFinish(false) }) { Text(if (canLock) "ロックなしで始める" else "始める") }
        }
    }
}
