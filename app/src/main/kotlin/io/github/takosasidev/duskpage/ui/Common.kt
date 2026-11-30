@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.takosasidev.duskpage.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.takosasidev.duskpage.core.EntryRules
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.MoodStats
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.data.PhotoLoader
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private const val THUMBNAIL_PX = 192
private const val FULL_PX = 1600

/** 読み込み中と「読めなかった」を区別する。 */
private data class PhotoLoad(val bitmap: Bitmap?, val loading: Boolean)

@Composable
private fun rememberPhoto(name: String, reqPx: Int): PhotoLoad {
    val context = LocalContext.current
    var load by remember(name, reqPx) {
        val cached = PhotoLoader.cached(name, reqPx)
        mutableStateOf(PhotoLoad(cached, cached == null))
    }
    LaunchedEffect(name, reqPx) {
        if (load.loading) load = PhotoLoad(PhotoLoader.decodeSampled(context, name, reqPx), loading = false)
    }
    return load
}

@Composable
private fun PhotoImage(name: String, reqPx: Int, scale: ContentScale, modifier: Modifier = Modifier) {
    val load = rememberPhoto(name, reqPx)
    Box(modifier, contentAlignment = Alignment.Center) {
        val bitmap = load.bitmap
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "添付の写真",
                contentScale = scale,
                modifier = Modifier.fillMaxSize(),
            )
            load.loading -> Unit
            // ファイルが消えている・壊れているときは、落とさずに代わりの絵を出す。
            else -> Icon(
                Icons.Filled.ImageNotSupported,
                contentDescription = "写真を読めませんでした",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PhotoThumb(
    name: String,
    modifier: Modifier = Modifier,
    thumbSize: Dp = 72.dp,
    corner: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
) {
    PhotoImage(
        name,
        THUMBNAIL_PX,
        ContentScale.Crop,
        modifier
            .size(thumbSize)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "写真を大きく見る", onClick = onClick) else Modifier),
    )
}

/** 写真を画面いっぱいに出す。 */
@Composable
fun PhotoViewerDialog(name: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            PhotoImage(name, FULL_PX, ContentScale.Fit, Modifier.fillMaxSize())
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "閉じる", tint = Color.White)
            }
        }
    }
}

/** タグの小さな札。タグの色の淡い地に、同じ色の濃い文字で名前を書く(色だけに頼らない)。 */
@Composable
fun TagLabel(tag: Tag) {
    val (background, foreground) = tagTones(Color(tag.colorArgb))
    Text(
        tag.name,
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(background).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 気分の札。満ち方のアイコンと、段階の名前を並べる。 */
@Composable
private fun MoodLabel(level: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MoodIcon(level, iconSize = 16.dp)
        Text(Mood.label(level), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun weekday(entry: JournalEntry): String = entry.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.JAPAN)

/**
 * 一覧の 1 件。左に日付の札(日と曜日)、中に題・本文の頭・気分とタグ、右に写真。
 * [shape] はまとまりの中の位置で変わる(端だけ大きく丸める)。
 */
@Composable
fun EntryCard(
    entry: JournalEntry,
    tags: List<Tag>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
) {
    val entryTags = remember(entry.tagIds, tags) { tags.filter { it.id in entry.tagIds } }
    val scheme = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            // 日付は読み上げでは年月日まで言う(札の数字だけでは月が分からない)
            Column(
                Modifier.width(48.dp).clearAndSetSemantics { contentDescription = Format.date(entry.date) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${entry.date.dayOfMonth}", style = MaterialTheme.typography.headlineSmallEmphasized, color = scheme.primary)
                Text(weekday(entry), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val title = entry.title
                if (title != null) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entry.body.isNotBlank()) {
                    Text(
                        EntryRules.excerpt(entry.body),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = if (title != null) scheme.onSurfaceVariant else scheme.onSurface,
                        maxLines = if (title != null) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val mood = entry.moodLevel
                if (mood != null || entryTags.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (mood != null) MoodLabel(mood)
                        entryTags.forEach { TagLabel(it) }
                    }
                }
            }
            entry.photos.firstOrNull()?.let { first ->
                Box(Modifier.padding(start = 12.dp)) {
                    PhotoThumb(first, thumbSize = 64.dp)
                    if (entry.photos.size > 1) {
                        Text(
                            "${entry.photos.size} 枚",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 記録を月ごとの見出しで分け、月の中は 1 つのまとまり(端だけ大きく丸め、間は細い隙間)にして並べる。
 * [entries] は新しい順に並んでいる前提。
 */
fun LazyListScope.entriesByMonth(entries: List<JournalEntry>, tags: List<Tag>, onOpen: (Long) -> Unit) {
    entries.groupBy { YearMonth.from(it.date) }.forEach { (month, inMonth) ->
        // contentType を分けると、流したときに見出しとカードがそれぞれの形の部品から使い回される
        item(key = "month-$month", contentType = "month") { MonthHeader(month, inMonth.size) }
        itemsIndexed(inMonth, key = { _, e -> e.id }, contentType = { _, _ -> "entry" }) { i, e ->
            EntryCard(
                e,
                tags,
                onClick = { onOpen(e.id) },
                shape = groupShape(i, inMonth.size),
                modifier = Modifier.padding(bottom = if (i == inMonth.lastIndex) 0.dp else 3.dp),
            )
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            Format.month(month),
            style = MaterialTheme.typography.titleMediumEmphasized,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Text("$count 件", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 確かめのダイアログの共通の形。上に記号、題、説明の順に置く。
 * 消す・置き換えるなど元に戻せない操作([destructive])は、決める側のボタンを危険の色にする(文言でも何が起きるかを書く)。
 * やめる側のボタンは、どれも同じ強さの文字のボタン。
 */
@Composable
fun ConfirmDialog(
    icon: ImageVector,
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    text: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, contentDescription = null, tint = if (destructive) scheme.error else scheme.secondary) },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = text,
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                colors = if (destructive) ButtonDefaults.textButtonColors(contentColor = scheme.error) else ButtonDefaults.textButtonColors(),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

/** まとまりの見出し。 */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** 見出しと、角の丸いまとまり。行どうしは細い隙間で区切る(Android 16 の設定の画面と同じ形)。 */
@Composable
fun Group(title: String?, vararg rows: @Composable ColumnScope.() -> Unit) = Group(title, rows.toList())

@Composable
fun Group(title: String?, rows: List<@Composable ColumnScope.() -> Unit>) {
    if (title != null) GroupTitle(title)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row ->
            Surface(Modifier.fillMaxWidth(), shape = groupShape(i, rows.size), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column { row() }
            }
        }
    }
}

/** まとまりの下に添える注意書き。 */
@Composable
fun GroupNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
    )
}

/** 行の頭の丸いアイコン。 */
@Composable
fun LeadingIcon(icon: ImageVector) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp)) }
}

/**
 * 気分(1〜5)の折れ線。値が無い所は点を打たず、線もそこで切る。
 * 図の中身は [description] で読み上げに渡す。後ろに淡い枠を敷き、点は気分の色で打つ。
 */
@Composable
fun MoodLineChart(
    values: List<Double?>,
    description: String,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    // 図は、まとまりの地より一段明るい(ダークでは暗い)紙の上に描く
    val ring = MaterialTheme.colorScheme.surfaceContainerLowest
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ring)
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
            .semantics { contentDescription = description },
    ) {
        Row(Modifier.fillMaxWidth().height(160.dp)) {
            Column(Modifier.padding(end = 8.dp).height(160.dp), verticalArrangement = Arrangement.SpaceBetween) {
                (Mood.MAX downTo Mood.MIN step 2).forEach { Text("$it", style = labelStyle, color = labelColor) }
            }
            Canvas(Modifier.weight(1f).height(160.dp).padding(vertical = 8.dp)) {
                val span = (Mood.MAX - Mood.MIN).toFloat()
                fun y(v: Double) = size.height * (1f - (v.toFloat() - Mood.MIN) / span)
                fun x(i: Int) = if (values.size <= 1) size.width / 2f else size.width * i / (values.size - 1)
                for (level in Mood.levels) {
                    drawLine(grid, Offset(0f, y(level.toDouble())), Offset(size.width, y(level.toDouble())), strokeWidth = 1.dp.toPx())
                }
                var prev: Offset? = null
                values.forEachIndexed { i, v ->
                    val point = v?.let { Offset(x(i), y(it)) }
                    val from = prev
                    if (point != null && from != null) {
                        drawLine(line, from, point, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                    prev = point
                }
                // 点は線の上に重ねる(線に隠れないように後から描く)
                values.forEachIndexed { i, v ->
                    if (v != null) {
                        val center = Offset(x(i), y(v))
                        drawCircle(ring, radius = 5.dp.toPx(), center = center)
                        drawCircle(moodColor(MoodStats.representative(v)),radius = 3.5.dp.toPx(), center = center)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(startLabel, style = labelStyle, color = labelColor)
            Text(endLabel, style = labelStyle, color = labelColor)
        }
    }
}
