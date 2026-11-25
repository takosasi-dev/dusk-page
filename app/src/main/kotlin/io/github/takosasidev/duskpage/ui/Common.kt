@file:OptIn(ExperimentalLayoutApi::class)

package io.github.takosasidev.duskpage.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.takosasidev.duskpage.core.EntryRules
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.data.PhotoLoader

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
fun PhotoThumb(name: String, modifier: Modifier = Modifier, thumbSize: Dp = 72.dp, onClick: (() -> Unit)? = null) {
    PhotoImage(
        name,
        THUMBNAIL_PX,
        ContentScale.Crop,
        modifier
            .size(thumbSize)
            .clip(MaterialTheme.shapes.small)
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

/** タグの小さなラベル。色の点と名前を並べる(色だけに頼らない)。 */
@Composable
fun TagLabel(tag: Tag) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(tag.colorArgb)))
        Text(
            tag.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/** 一覧の 1 件。紙のカードのように、余白を広めに取る。 */
@Composable
fun EntryCard(entry: JournalEntry, tags: List<Tag>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val entryTags = remember(entry.tagIds, tags) { tags.filter { it.id in entry.tagIds } }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoodIcon(entry.moodLevel, iconSize = 20.dp)
                    Text(
                        Format.date(entry.date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                entry.title?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (entry.body.isNotBlank()) {
                    Text(
                        EntryRules.excerpt(entry.body),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entryTags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        entryTags.forEach { TagLabel(it) }
                    }
                }
            }
            entry.photos.firstOrNull()?.let { first ->
                Column(horizontalAlignment = Alignment.End) {
                    PhotoThumb(first, thumbSize = 56.dp)
                    if (entry.photos.size > 1) {
                        Text("${entry.photos.size} 枚", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * 気分(1〜5)の折れ線。値が無い所は点を打たず、線もそこで切る。
 * 図の中身は [description] で読み上げに渡す。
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
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth().height(160.dp)) {
            Column(Modifier.padding(end = 6.dp).height(160.dp), verticalArrangement = Arrangement.SpaceBetween) {
                (Mood.MAX downTo Mood.MIN step 2).forEach { Text("$it", style = labelStyle, color = labelColor) }
            }
            Canvas(Modifier.weight(1f).height(160.dp).padding(vertical = 8.dp)) {
                val span = (Mood.MAX - Mood.MIN).toFloat()
                fun y(v: Double) = size.height * (1f - (v.toFloat() - Mood.MIN) / span)
                fun x(i: Int) = if (values.size <= 1) size.width / 2f else size.width * i / (values.size - 1)
                for (level in Mood.levels) {
                    drawLine(grid, Offset(0f, y(level.toDouble())), Offset(size.width, y(level.toDouble())), strokeWidth = 1f)
                }
                var prev: Offset? = null
                values.forEachIndexed { i, v ->
                    val point = v?.let { Offset(x(i), y(it)) }
                    val from = prev
                    if (point != null) {
                        if (from != null) drawLine(line, from, point, strokeWidth = 4f)
                        drawCircle(line, radius = 6f, center = point)
                    }
                    prev = point
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(startLabel, style = labelStyle, color = labelColor)
            Text(endLabel, style = labelStyle, color = labelColor)
        }
    }
}
