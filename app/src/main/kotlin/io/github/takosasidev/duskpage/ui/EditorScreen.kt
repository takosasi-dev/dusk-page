@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.takosasidev.duskpage.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.EntryRules
import io.github.takosasidev.duskpage.core.Format
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.Prompts
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.core.Tags
import io.github.takosasidev.duskpage.data.PhotoStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 1 回の選択で取り込める枚数。 */
private const val MAX_PHOTO_PICK = 10

/**
 * 記録を書く・直す画面。書き始めるまでに何も強制しない(気分・題・タグ・写真は全部任意)。
 * [entryId] に当たる記録が無ければ、[initialDate] の新しい記録として始める。
 */
@Composable
fun EditorScreen(entryId: Long, initialDate: LocalDate, shared: JournalViewModel, onDone: () -> Unit) {
    val vm: EditorViewModel = viewModel()
    val settings = shared.settings.collectAsStateWithLifecycle().value ?: AppSettings()
    val tags by shared.tags.collectAsStateWithLifecycle()
    val allEntries by shared.entries.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(entryId) { vm.load(entryId, initialDate) }
    LaunchedEffect(vm.done) { if (vm.done) onDone() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    val draft = vm.draft
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var promptHidden by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }

    // 書きかけがあるときは、黙って捨てない。
    val leave: () -> Unit = {
        if (vm.dirty) showDiscard = true else vm.discard()
    }
    BackHandler(enabled = draft != null) { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew || (draft == null && entryId <= 0L)) "新しい記録" else "記録の編集") },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    if (draft != null && !vm.isNew) {
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "この記録を削除")
                        }
                    }
                    TextButton(onClick = { vm.save() }, enabled = vm.canSave) { Text("保存") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (draft != null) {
                OutlinedButton(onClick = { showDate = true }) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Format.date(draft.date))
                }

                PromptCard(
                    usedId = draft.promptUsedId,
                    offer = vm.isNew && settings.promptEnabled && !promptHidden,
                    date = draft.date,
                    skip = vm.promptSkip,
                    onUse = { id -> vm.edit { it.copy(promptUsedId = id) } },
                    onNext = { vm.promptSkip++ },
                    onHide = { promptHidden = true },
                )

                MoodSelector(draft.mood) { mood -> vm.edit { it.copy(mood = mood) } }

                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { v -> vm.edit { it.copy(title = v.take(EntryRules.MAX_TITLE)) } },
                    label = { Text("題(任意)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { v -> vm.edit { it.copy(body = v) } },
                    label = { Text("本文") },
                    minLines = 8,
                    textStyle = LocalTextStyle.current.merge(bodyTextStyle(settings)),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )

                TagFields(
                    tags = tags,
                    counts = remember(allEntries) { Tags.useCounts(allEntries.orEmpty()) },
                    selectedIds = draft.tagIds,
                    onChange = { ids -> vm.edit { it.copy(tagIds = ids) } },
                    onCreate = { name ->
                        shared.addTag(name, Tags.palette[tags.size % Tags.palette.size]) { tag ->
                            vm.edit { it.copy(tagIds = (it.tagIds + tag.id).distinct()) }
                        }
                    },
                )

                PhotoFields(
                    photos = draft.photos,
                    importing = vm.importing,
                    onPicked = { vm.addPhotos(it) },
                    onCaptured = { vm.addPhotos(listOf(it), fromCamera = true) },
                    onError = { vm.message = it },
                    onOpen = { viewing = it },
                    onRemove = { vm.removePhoto(it) },
                )
            }
        }
    }

    if (showDate && draft != null) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = draft.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            vm.edit { it.copy(date = picked) }
                        }
                        showDate = false
                    },
                ) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("キャンセル") } },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("この記録を削除しますか?") },
            text = { Text("削除すると元に戻せません。添付の写真も消えます。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        vm.delete()
                    },
                ) { Text("削除する") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("キャンセル") } },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("保存せずに閉じますか?") },
            text = { Text("書いた内容は保存されていません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscard = false
                        vm.discard()
                    },
                ) { Text("保存せずに閉じる") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("書き続ける") } },
        )
    }

    viewing?.let { name -> PhotoViewerDialog(name) { viewing = null } }
}

/** 書く事に迷ったときの質問。使うと決めた質問は、記録と一緒に残る。 */
@Composable
private fun PromptCard(
    usedId: Long?,
    offer: Boolean,
    date: LocalDate,
    skip: Int,
    onUse: (Long?) -> Unit,
    onNext: () -> Unit,
    onHide: () -> Unit,
) {
    val used = Prompts.byId(usedId)
    if (used == null && !offer) return
    val prompt = used ?: Prompts.pick(date, skip)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                if (used != null) "質問" else "書く事に迷ったら(${prompt.category})",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(prompt.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (used != null) {
                    TextButton(onClick = { onUse(null) }) { Text("質問を外す") }
                } else {
                    TextButton(onClick = onHide) { Text("閉じる") }
                    TextButton(onClick = onNext) { Text("別の質問") }
                    TextButton(onClick = { onUse(prompt.id) }) { Text("この質問で書く") }
                }
            }
        }
    }
}

/** 気分の 5 段階。任意なので、選んだ物をもう一度押すと外れる。 */
@Composable
private fun MoodSelector(mood: Int?, onChange: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("気分(任意)", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Mood.levels.forEach { level ->
                val selected = mood == level
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onChange(if (selected) null else level) },
                        )
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MoodIcon(level, iconSize = 32.dp)
                    Text(Mood.label(level), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** タグ。入力の途中で、前に使ったタグをよく使う順に出す。無い名前はその場で作れる。 */
@Composable
private fun TagFields(
    tags: List<Tag>,
    counts: Map<Long, Int>,
    selectedIds: List<Long>,
    onChange: (List<Long>) -> Unit,
    onCreate: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val typed = Tags.normalizeName(query)
    val addTyped: () -> Unit = {
        if (typed.isNotEmpty()) {
            val existing = Tags.findByName(tags, typed)
            if (existing != null) onChange((selectedIds + existing.id).distinct()) else onCreate(typed)
            query = ""
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("タグ(任意)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.filter { it.id in selectedIds }.forEach { tag ->
                InputChip(
                    selected = true,
                    onClick = { onChange(selectedIds - tag.id) },
                    label = { Text(tag.name) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "タグを外す",
                            modifier = Modifier.size(InputChipDefaults.IconSize),
                        )
                    },
                )
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(Tags.MAX_NAME) },
            label = { Text("タグを追加") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addTyped() }),
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tags.suggest(query, tags, counts, selectedIds.toSet()).forEach { tag ->
                SuggestionChip(
                    onClick = {
                        onChange((selectedIds + tag.id).distinct())
                        query = ""
                    },
                    label = { Text(tag.name) },
                )
            }
            if (typed.isNotEmpty() && Tags.findByName(tags, typed) == null) {
                AssistChip(
                    onClick = addTyped,
                    label = { Text("「$typed」を作る") },
                    leadingIcon = {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                    },
                )
            }
        }
    }
}

/**
 * 添付の写真。選ぶのは写真の選択画面、撮るのはカメラのアプリなので、どちらも権限は要らない。
 * 取り込んだ写真は縮めてアプリの中に写すので、元の写真を端末から消しても残る。
 */
@Composable
private fun PhotoFields(
    photos: List<String>,
    importing: Boolean,
    onPicked: (List<Uri>) -> Unit,
    onCaptured: (Uri) -> Unit,
    onError: (String) -> Unit,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val context = LocalContext.current
    val pickContract = remember { ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTO_PICK) }
    val picker = rememberLauncherForActivityResult(pickContract) { uris -> onPicked(uris) }
    // 撮っている間に画面が作り直されても、書き先を覚えておく。
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) onCaptured(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("写真(任意)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !importing,
                onClick = {
                    AppLock.expectExternal()
                    runCatching {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }.onFailure { onError("写真の選択画面を開けませんでした") }
                },
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("写真を選ぶ")
            }
            OutlinedButton(
                enabled = !importing,
                onClick = {
                    runCatching {
                        val uri = PhotoStore.newCameraUri(context)
                        cameraUri = uri
                        AppLock.expectExternal()
                        camera.launch(uri)
                    }.onFailure { onError("カメラを開けませんでした") }
                },
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("撮る")
            }
        }
        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (photos.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.forEach { name ->
                    Box {
                        PhotoThumb(name, thumbSize = 96.dp, onClick = { onOpen(name) })
                        IconButton(onClick = { onRemove(name) }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "写真を外す",
                                tint = Color.White,
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small),
                            )
                        }
                    }
                }
            }
        }
    }
}
