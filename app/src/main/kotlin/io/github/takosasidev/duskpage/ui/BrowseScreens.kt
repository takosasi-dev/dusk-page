@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

/** ホーム。連続の日数と今日の状態、その下に新しい順の記録。 */
@Composable
fun HomeScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onNew: () -> Unit, onSearch: () -> Unit) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DuskPage") },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "記録を探す") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                text = { Text("書く") },
            )
        },
    ) { padding ->
        val list = entries
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // null の間はまだ読めていない。空の案内を一瞬出さないよう、何も出さない。
            if (list != null) {
                item(key = "streak") { StreakCard(list) }
                if (list.isEmpty()) item(key = "empty") { EmptyState(onNew) }
                items(list, key = { it.id }) { e -> EntryCard(e, tags, onClick = { onOpen(e.id) }) }
            }
        }
    }
}

/** 連続の日数は控えめに出す。途切れても、数字が戻るだけで何も言わない。 */
@Composable
private fun StreakCard(entries: List<JournalEntry>) {
    val today = LocalDate.now()
    val dates = remember(entries) { entries.map { it.date }.toSet() }
    val streak = Streak.current(dates, today)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("連続記録", style = MaterialTheme.typography.labelLarge)
                Text(Streak.todayStatus(dates, today), style = MaterialTheme.typography.bodyMedium)
            }
            // 日数が変わったときだけ、静かに入れ替わる。
            AnimatedContent(targetState = streak, label = "streak") { days ->
                Text("$days 日", style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

@Composable
private fun EmptyState(onNew: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("最初の 1 件を書いてみませんか", style = MaterialTheme.typography.titleMedium)
        Text(
            "ひとことでも、気分だけでも残せます。\nたとえば「${Prompts.pick(LocalDate.now()).text}」",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onNew) { Text("書いてみる") }
    }
}

/** 前の月・次の月へ送る見出し。 */
@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前の月")
        }
        Text(Format.month(month), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(month.plusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次の月")
        }
    }
}

/** 月の表。記録がある日を気分の色で塗り、色に頼らないよう気分のアイコン(満ち方)も添える。 */
@Composable
fun CalendarScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onNewOn: (LocalDate) -> Unit) {
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.parse(selectedText)
    val byDay = remember(entries) { entries.groupBy { it.date } }
    val moods = remember(entries) { MoodStats.dayAverages(entries) }

    Scaffold(topBar = { TopAppBar(title = { Text("カレンダー") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MonthSwitcher(month) { monthText = it.toString() }
            Row(Modifier.fillMaxWidth()) {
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
            CalendarGrid.cells(month).chunked(7).forEach { week ->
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
            Text(
                "色と円の満ち方が、その日の気分(複数あれば平均)です。点は、気分を付けていない記録がある日です。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(Format.date(selected), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { onNewOn(selected) }) { Text("この日に書く") }
            }
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val dayEntries = byDay[selected].orEmpty()
                if (dayEntries.isEmpty()) {
                    Text("この日の記録はありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                dayEntries.forEach { e -> EntryCard(e, tags, onClick = { onOpen(e.id) }) }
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
    val shape = MaterialTheme.shapes.small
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
            .background(level?.let { moodColor(it).copy(alpha = 0.35f) } ?: Color.Transparent)
            .then(
                when {
                    selected -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    isToday -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
                    else -> Modifier
                },
            )
            .clickable(onClickLabel = "この日を選ぶ", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("${day.dayOfMonth}", style = MaterialTheme.typography.bodyMedium)
        when {
            level != null -> MoodIcon(level, iconSize = 14.dp)
            count > 0 -> Box(Modifier.padding(4.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
            else -> Spacer(Modifier.size(14.dp))
        }
    }
}

/** 検索。言葉・タグ・気分を重ねて絞り込む。 */
@Composable
fun SearchScreen(vm: JournalViewModel, onOpen: (Long) -> Unit, onBack: () -> Unit) {
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var keyword by rememberSaveable { mutableStateOf("") }
    // 記録を開いて戻っても条件が残るよう、保存できる形(文字)で持つ。
    var tagText by rememberSaveable { mutableStateOf("[]") }
    var moodText by rememberSaveable { mutableStateOf("[]") }
    val tagIds = ListCodec.decodeIds(tagText)
    val moods = ListCodec.decodeIds(moodText)
    val query = EntryQuery(keyword, tagIds.toSet(), moods.map { it.toInt() }.toSet())
    val results = remember(entries, query) { EntryFilter.apply(entries, query) }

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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "keyword") {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("本文や題の言葉") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "moods") {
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
            if (tags.isNotEmpty()) {
                item(key = "tags") {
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
            item(key = "count") {
                Text(
                    if (query.isEmpty) "全 ${results.size} 件" else "${results.size} 件が見つかりました",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(results, key = { it.id }) { e -> EntryCard(e, tags, onClick = { onOpen(e.id) }) }
        }
    }
}
