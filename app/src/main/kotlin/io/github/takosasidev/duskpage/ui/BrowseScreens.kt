@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.takosasidev.duskpage.ui

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.CalendarGrid
import io.github.takosasidev.duskpage.core.EntryFilter
import io.github.takosasidev.duskpage.core.EntryQuery
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.ListCodec
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.MoodStats
import io.github.takosasidev.duskpage.core.Prompts
import io.github.takosasidev.duskpage.core.Streak
import java.time.LocalDate
import java.time.YearMonth

/** ホーム。連続の日数と今日の状態、その下に新しい順の記録(月ごとのまとまり)。 */
@Composable
fun HomeScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onNew: () -> Unit, onSearch: () -> Unit) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("DuskPage") },
                subtitle = { entries?.let { Text("${it.size} 件の記録") } },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "記録を探す") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                // この版の ExtendedFloatingActionButton は text を読み上げから外すので、名前は icon に持たせる
                icon = { Icon(Icons.Filled.Edit, contentDescription = "書く") },
                text = { Text("書く") },
            )
        },
    ) { padding ->
        val list = entries
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        ) {
            // null の間はまだ読めていない。空の案内を一瞬出さないよう、何も出さない。
            if (list != null) {
                item(key = "streak") { StreakCard(list) }
                if (list.isEmpty()) item(key = "empty") { EmptyState(onNew) }
                entriesByMonth(list, tags, onOpen)
            }
        }
    }
}

/** 連続の日数は控えめに出す。途切れても、数字が戻るだけで何も言わない。 */
@Composable
private fun StreakCard(entries: List<JournalEntry>) {
    val today = rememberToday()
    val dates = remember(entries) { entries.map { it.date }.toSet() }
    val streak = Streak.current(dates, today)
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, end = 24.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = scheme.onPrimary)
            }
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("連続記録", style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer)
                Text(Streak.todayStatus(dates, today), style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer)
            }
            // 日数が変わったときだけ、静かに入れ替わる。
            AnimatedContent(targetState = streak, label = "streak") { days ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$days", style = MaterialTheme.typography.displaySmallEmphasized, color = scheme.onSecondaryContainer)
                    Text(
                        " 日",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onNew: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("最初の 1 件を書いてみませんか", style = MaterialTheme.typography.titleMediumEmphasized)
        Text(
            "ひとことでも、気分だけでも残せます。\nたとえば「${Prompts.pick(LocalDate.now()).text}」",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onNew, modifier = Modifier.padding(top = 4.dp)) { Text("書いてみる") }
    }
}

/** 前の月・次の月へ送る見出し。押すと形が変わるトーンのボタン。 */
@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        FilledTonalIconButton(onClick = { onChange(month.minusMonths(1)) }, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前の月")
        }
        Text(Format.month(month), style = MaterialTheme.typography.titleLargeEmphasized)
        FilledTonalIconButton(onClick = { onChange(month.plusMonths(1)) }, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次の月")
        }
    }
}

/** 月の表。記録がある日を気分の色で塗り、色に頼らないよう気分のアイコン(満ち方)も添える。 */
@Composable
fun CalendarScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onNewOn: (LocalDate) -> Unit) {
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val today = rememberToday()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.parse(selectedText)
    val byDay = remember(entries) { entries.groupBy { it.date } }
    val moods = remember(entries) { MoodStats.dayAverages(entries) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar(title = { Text("カレンダー") }, scrollBehavior = scrollBehavior) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.padding(horizontal = 4.dp)) { MonthSwitcher(month) { monthText = it.toString() } }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        listOf("日", "月", "火", "水", "木", "金", "土").forEach {
                            Text(
                                it,
                                Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // 日が 1 つも無い週(表の最後の空いた段)は描かない
                    CalendarGrid.cells(month).chunked(7).filter { w -> w.any { it != null } }.forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { day ->
                                DayCell(
                                    day = day,
                                    count = byDay[day]?.size ?: 0,
                                    mood = moods[day],
                                    selected = day == selected,
                                    isToday = day == today,
                                    onClick = { if (day != null) selectedText = day.toString() },
                                )
                            }
                        }
                    }
                }
            }
            GroupNote("色と円の満ち方が、その日の気分(複数あれば平均)です。点は、気分を付けていない記録がある日です。")
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, top = 20.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(Format.date(selected), style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { onNewOn(selected) }) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("この日に書く")
                }
            }
            val dayEntries = byDay[selected].orEmpty()
            if (dayEntries.isEmpty()) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "この日の記録はありません",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                dayEntries.forEachIndexed { i, e ->
                    EntryCard(e, tags, onClick = { onOpen(e.id) }, shape = groupShape(i, dayEntries.size))
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    day: LocalDate?,
    count: Int,
    mood: Double?,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    if (day == null) {
        Spacer(Modifier.weight(1f).height(56.dp))
        return
    }
    val level = mood?.let(MoodStats::representative)
    val shape = RoundedCornerShape(16.dp)
    val scheme = MaterialTheme.colorScheme
    val description = buildString {
        append("${day.monthValue}月${day.dayOfMonth}日")
        if (count > 0) append("、記録 $count 件")
        if (level != null) append("、気分 ${Mood.label(level)}")
        if (isToday) append("、今日")
    }
    Column(
        Modifier
            .weight(1f)
            .height(56.dp)
            .padding(2.dp)
            .clip(shape)
            .background(level?.let { moodColor(it).copy(alpha = 0.32f) } ?: Color.Transparent)
            .then(
                when {
                    selected -> Modifier.border(2.dp, scheme.primary, shape)
                    isToday -> Modifier.border(1.dp, scheme.outline, shape)
                    else -> Modifier
                },
            )
            .clickable(onClickLabel = "この日を選ぶ", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text(
            "${day.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || selected) FontWeight.Bold else null,
            color = if (isToday) scheme.primary else scheme.onSurface,
        )
        when {
            level != null -> MoodIcon(level, iconSize = 14.dp)
            count > 0 -> Box(Modifier.padding(4.dp).size(6.dp).clip(CircleShape).background(scheme.outline))
            else -> Spacer(Modifier.size(14.dp))
        }
    }
}

/** 検索。言葉・タグ・気分を重ねて絞り込む。 */
@Composable
fun SearchScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onBack: () -> Unit) {
    // null は読み込み中。その間は「見つからない」の案内を出さない
    val loaded = vm.entries.collectAsStateWithLifecycle().value
    val entries = loaded.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var keyword by rememberSaveable { mutableStateOf("") }
    // 記録を開いて戻っても条件が残るよう、保存できる形(文字)で持つ。
    var tagText by rememberSaveable { mutableStateOf("[]") }
    var moodText by rememberSaveable { mutableStateOf("[]") }
    val tagIds = ListCodec.decodeIds(tagText)
    val moods = ListCodec.decodeIds(moodText)
    val query = EntryQuery(keyword, tagIds.toSet(), moods.map { it.toInt() }.toSet())
    val results = remember(entries, query) { EntryFilter.apply(entries, query) }
    val focus = LocalFocusManager.current

    fun toggled(ids: List<Long>, id: Long): String = ListCodec.encodeIds(if (id in ids) ids - id else ids + id)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("記録を探す") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        ) {
            item(key = "keyword") {
                // 丸い検索欄(下線を引かない)。言葉は欄の中の薄い字で示す
                TextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    placeholder = { Text("本文や題の言葉") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (keyword.isNotEmpty()) {
                            IconButton(onClick = { keyword = "" }) { Icon(Icons.Filled.Close, contentDescription = "言葉を消す") }
                        }
                    },
                    singleLine = true,
                    // 確定のキーでキーボードを閉じ、結果を見やすくする(絞り込みは打つたびに済んでいる)
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "本文や題の言葉" },
                )
            }
            item(key = "moods") {
                Column {
                    FilterLabel("気分")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Mood.levels.forEach { level ->
                            FilterChip(
                                selected = level.toLong() in moods,
                                onClick = { moodText = toggled(moods, level.toLong()) },
                                label = { Text(Mood.label(level)) },
                                leadingIcon = { MoodIcon(level, iconSize = 18.dp) },
                            )
                        }
                    }
                }
            }
            if (tags.isNotEmpty()) {
                item(key = "tags") {
                    Column {
                        FilterLabel("タグ")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tags.forEach { tag ->
                                FilterChip(
                                    selected = tag.id in tagIds,
                                    onClick = { tagText = toggled(tagIds, tag.id) },
                                    label = { Text(tag.name) },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "count") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (query.isEmpty) "全 ${results.size} 件" else "${results.size} 件が見つかりました",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (!query.isEmpty) {
                        TextButton(
                            onClick = {
                                keyword = ""
                                tagText = "[]"
                                moodText = "[]"
                            },
                        ) { Text("条件を外す") }
                    }
                }
            }
            if (loaded != null && results.isEmpty()) {
                item(key = "none") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                if (entries.isEmpty()) "まだ記録がありません" else "当てはまる記録はありません",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                            )
                            if (entries.isNotEmpty()) {
                                Text(
                                    "言葉を短くするか、条件を減らしてみてください。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
            entriesByMonth(results, tags, onOpen)
        }
    }
}

/** 絞り込みの札の並びの上に置く、小さな名前。 */
@Composable
private fun FilterLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp),
    )
}
