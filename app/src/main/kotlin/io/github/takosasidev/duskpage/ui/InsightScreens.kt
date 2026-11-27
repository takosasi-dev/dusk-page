@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.takosasidev.duskpage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.InsightResult
import io.github.takosasidev.duskpage.core.MoodStats
import io.github.takosasidev.duskpage.core.TagInsight
import io.github.takosasidev.duskpage.core.TagInsights
import io.github.takosasidev.duskpage.core.Trend
import io.github.takosasidev.duskpage.core.YearlyReview
import io.github.takosasidev.duskpage.core.YearlyReviews
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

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

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { LargeFlexibleTopAppBar(title = { Text("ふりかえり") }, scrollBehavior = scrollBehavior) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
        ) {
            val monthLine = MoodStats.monthText(summary)
            Group(
                "月の気分",
                {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MonthSwitcher(month) { monthText = it.toString() }
                        Text(monthLine, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                        if (summary.moodCount > 0) {
                            MoodLineChart(
                                values = summary.daily,
                                description = "日ごとの気分の折れ線。$monthLine",
                                startLabel = "1日",
                                endLabel = "${month.lengthOfMonth()}日",
                            )
                        }
                    }
                },
            )

            when (insight) {
                is InsightResult.Gathering -> Group("タグ別の傾向", {
                    Text(insight.text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                })
                is InsightResult.Ready -> Group(
                    "タグ別の傾向",
                    insight.insights.map<TagInsight, @Composable ColumnScope.() -> Unit> { item -> { InsightRow(item) } },
                )
            }
            GroupNote(
                "ここに出るのは、記録を数えた結果です(タグあり・タグなしの記録がそれぞれ ${TagInsights.MIN_ENTRIES} 件以上あるタグだけ)。" +
                    "診断や評価ではありません。つらい状態が続くときは、医療機関や相談窓口など、専門家への相談も考えてみてください。",
            )

            Group("年間", {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onYearly).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LeadingIcon(Icons.Outlined.AutoAwesome)
                    Text(
                        "年間のふりかえりを見る",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            })
        }
    }
}

/** タグ別の傾向の 1 行。向きは矢印の形と文の両方で示す(色だけに頼らない)。 */
@Composable
private fun InsightRow(item: TagInsight) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LeadingIcon(
            when (item.trend) {
                Trend.HIGHER -> Icons.AutoMirrored.Filled.TrendingUp
                Trend.LOWER -> Icons.AutoMirrored.Filled.TrendingDown
                Trend.SIMILAR -> Icons.AutoMirrored.Filled.TrendingFlat
            },
        )
        Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.text, style = MaterialTheme.typography.bodyLarge)
            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                pageSpacing = 12.dp,
            ) { page ->
                // 1 枚ずつ、角の大きいカードに載せる
                Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Slide(page, review)
                    }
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 今のページは長い棒、ほかは点(位置は数字でも出す)
                    repeat(SLIDE_COUNT) { i ->
                        val current = i == pager.currentPage
                        Box(
                            Modifier
                                .height(8.dp)
                                .width(if (current) 20.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    Text(
                        "${pager.currentPage + 1} / $SLIDE_COUNT",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                TextButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < SLIDE_COUNT - 1,
                ) { Text("次へ") }
            }
        }
    }
}

/** 月ごとの件数の棒。棒の後ろに枠を敷き、上に件数、下に月を書く(読み上げは「1月 3 件」)。 */
@Composable
private fun MonthlyBars(counts: List<Int>) {
    val max = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        counts.forEachIndexed { i, count ->
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${i + 1}月 $count 件" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("$count", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Box(
                    Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(6.dp)).background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (count > 0) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(count / max.toFloat()).clip(RoundedCornerShape(6.dp)).background(scheme.primary))
                    }
                }
                Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Slide(page: Int, review: YearlyReview) {
    val big = MaterialTheme.typography.displayLargeEmphasized
    val bigColor = MaterialTheme.colorScheme.primary
    val head = MaterialTheme.typography.titleLargeEmphasized
    when (page) {
        0 -> {
            Text("${review.year}年に書いた記録", style = head)
            Text("${review.entryCount} 件", style = big, color = bigColor)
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
                Text(
                    "${i + 1}. $name($count 件)",
                    style = if (i == 0) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.titleLarge,
                    color = if (i == 0) bigColor else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
        else -> {
            Text("いちばん長く続いた日数", style = head)
            Text("${review.longestStreak} 日", style = big, color = bigColor)
            Text("月ごとの件数", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            MonthlyBars(review.monthlyCounts)
        }
    }
}
