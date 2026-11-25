@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.takosasidev.duskpage.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.InsightResult
import io.github.takosasidev.duskpage.core.MoodStats
import io.github.takosasidev.duskpage.core.TagInsights
import io.github.takosasidev.duskpage.core.YearlyReview
import io.github.takosasidev.duskpage.core.YearlyReviews
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/**
 * ふりかえり。月の気分の推移と、タグ別の傾向。
 * 出すのは数えた結果だけで、本文は読まない。良し悪しの判断や診断はしない。
 */
@Composable
fun InsightsScreen(vm: JournalViewModel, onYearly: () -> Unit) {
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    val summary = remember(entries, month) { MoodStats.month(entries, month) }
    val insight = remember(entries, tags) { TagInsights.of(entries, tags) }

    Scaffold(topBar = { TopAppBar(title = { Text("ふりかえり") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("月の気分")
            MonthSwitcher(month) { monthText = it.toString() }
            val monthLine = MoodStats.monthText(summary)
            Text(monthLine, style = MaterialTheme.typography.bodyLarge)
            if (summary.moodCount > 0) {
                MoodLineChart(
                    values = summary.daily,
                    description = "日ごとの気分の折れ線。$monthLine",
                    startLabel = "1日",
                    endLabel = "${month.lengthOfMonth()}日",
                )
            }

            SectionTitle("タグ別の傾向")
            when (insight) {
                is InsightResult.Gathering -> Text(insight.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is InsightResult.Ready -> insight.insights.forEach { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.text, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Text(
                "ここに出るのは、記録を数えた結果です(タグあり・タグなしの記録がそれぞれ ${TagInsights.MIN_ENTRIES} 件以上あるタグだけ)。" +
                    "診断や評価ではありません。つらい状態が続くときは、医療機関や相談窓口など、専門家への相談も考えてみてください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("年間")
            OutlinedButton(onClick = onYearly) { Text("年間のふりかえりを見る") }
        }
    }
}

private const val SLIDE_COUNT = 4

/**
 * 年間のふりかえり。件数・気分の推移・タグを 4 枚のスライドで見せる。
 * 本文の要約はしない。年の途中なら、今日までの分で集計していると書く。
 */
@Composable
fun YearlyScreen(vm: JournalViewModel, onBack: () -> Unit) {
    val entries = vm.entries.collectAsStateWithLifecycle().value.orEmpty()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    val review = remember(entries, tags, year) { YearlyReviews.of(entries, tags, year, today) }
    val pager = rememberPagerState(pageCount = { SLIDE_COUNT })
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${year}年のふりかえり") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
                actions = {
                    IconButton(onClick = { year-- }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前の年")
                    }
                    IconButton(onClick = { year++ }, enabled = year < today.year) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次の年")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (review.inProgress) {
                Text(
                    "集計期間(進行中): 今日までの記録で集計しています",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    Slide(page, review)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                    enabled = pager.currentPage > 0,
                ) { Text("前へ") }
                Text("${pager.currentPage + 1} / $SLIDE_COUNT", style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < SLIDE_COUNT - 1,
                ) { Text("次へ") }
            }
        }
    }
}

@Composable
private fun Slide(page: Int, review: YearlyReview) {
    val big = MaterialTheme.typography.displayMedium
    val head = MaterialTheme.typography.titleLarge
    when (page) {
        0 -> {
            Text("${review.year}年に書いた記録", style = head)
            Text("${review.entryCount} 件", style = big)
            Text("書いた日は ${review.daysWritten} 日", style = MaterialTheme.typography.bodyLarge)
        }
        1 -> {
            Text("気分の月別の推移", style = head)
            val average = review.moodAverage
            if (average == null) {
                Text("気分を付けた記録はありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                MoodLineChart(
                    values = review.monthlyMood,
                    description = "月ごとの気分の折れ線。年の平均 ${Format.average(average)}",
                    startLabel = "1月",
                    endLabel = "12月",
                )
                Text("年の平均 ${Format.average(average)}", style = MaterialTheme.typography.bodyLarge)
            }
        }
        2 -> {
            Text("よく使ったタグ", style = head)
            if (review.topTags.isEmpty()) {
                Text("タグを付けた記録はありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            review.topTags.forEachIndexed { i, (name, count) ->
                Text("${i + 1}. $name($count 件)", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
        }
        else -> {
            Text("いちばん長く続いた日数", style = head)
            Text("${review.longestStreak} 日", style = big)
            Text("月ごとの件数", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                review.monthlyCounts.forEachIndexed { i, count ->
                    Text("${i + 1}月 $count 件", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
