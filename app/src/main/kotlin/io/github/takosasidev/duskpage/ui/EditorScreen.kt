@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
                    Button(
                        onClick = { vm.save() },
                        enabled = vm.canSave,
                        modifier = Modifier.padding(start = 4.dp, end = 8.dp),
                    ) { Text("保存") }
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 大きな画面でも 1 行が長くなりすぎないよう、本文の幅に上限を置く
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (draft != null) {
                FilledTonalButton(onClick = { showDate = true }) {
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

                // 題と本文は枠で囲まず、紙に書くように見せる(読み返すときもこの画面で読むため)
                PageField(
                    value = draft.title,
                    onValueChange = { v -> vm.edit { it.copy(title = v.take(EntryRules.MAX_TITLE)) } },
                    placeholder = "題(任意)",
                    textStyle = MaterialTheme.typography.headlineSmallEmphasized,
                    singleLine = true,
                    modifier = Modifier.padding(top = 4.dp),
                )
                PageField(
                    value = draft.body,
                    onValueChange = { v -> vm.edit { it.copy(body = v) } },
                    placeholder = "本文",
                    textStyle = MaterialTheme.typography.bodyLarge.merge(bodyTextStyle(settings)),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.heightIn(min = 240.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 下の 2 段は draft をつかまず、タグと写真が変わったときだけ知らせる派生の値から読む
                // (draft を直に読むと、本文の 1 文字ごとに段とその中身が作り直される)。
                val tagCounts = remember(allEntries) { Tags.useCounts(allEntries.orEmpty()) }
                val selectedTagIds by remember(vm) { derivedStateOf { vm.draft?.tagIds.orEmpty() } }
                val photos by remember(vm) { derivedStateOf { vm.draft?.photos.orEmpty() } }
                val rows = remember(vm, tags, tagCounts) {
                    listOf<@Composable ColumnScope.() -> Unit>(
                        {
                            TagFields(
                                tags = tags,
                                counts = tagCounts,
                                selectedIds = selectedTagIds,
                                onChange = { ids -> vm.edit { it.copy(tagIds = ids) } },
                                onCreate = { name ->
                                    shared.addTag(name, Tags.palette[tags.size % Tags.palette.size]) { tag ->
                                        vm.edit { it.copy(tagIds = (it.tagIds + tag.id).distinct()) }
                                    }
                                },
                            )
                        },
                        {
                            PhotoFields(
                                photos = photos,
                                importing = vm.importing,
                                onPicked = { vm.addPhotos(it) },
                                onCaptured = { vm.addPhotos(listOf(it), fromCamera = true) },
                                onError = { vm.message = it },
                                onOpen = { viewing = it },
                                onRemove = { vm.removePhoto(it) },
                            )
                        },
                    )
                }
                Group(null, rows)
                Spacer(Modifier.height(8.dp))
            }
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
        ConfirmDialog(
            icon = Icons.Outlined.Delete,
            title = "この記録を削除しますか?",
            confirmLabel = "削除する",
            dismissLabel = "キャンセル",
            destructive = true,
            onConfirm = {
                showDelete = false
                vm.delete()
            },
            onDismiss = { showDelete = false },
        ) { Text("削除すると元に戻せません。添付の写真も消えます。") }
    }

    if (showDiscard) {
        ConfirmDialog(
            icon = Icons.Outlined.EditNote,
            title = "保存せずに閉じますか?",
            confirmLabel = "保存せずに閉じる",
            dismissLabel = "書き続ける",
            destructive = true,
            onConfirm = {
                showDiscard = false
                vm.discard()
            },
            onDismiss = { showDiscard = false },
        ) { Text("書いた内容は保存されていません。") }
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
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    if (used != null) "質問" else "書く事に迷ったら(${prompt.category})",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                prompt.text,
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.padding(top = 8.dp, end = 12.dp),
            )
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
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("気分(任意)", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Mood.levels.forEach { level ->
                    val selected = mood == level
                    // 選んだ物は気分の色の淡い地と太い字で示す(読み上げでは「選択済み」と伝わる)
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) moodColor(level).copy(alpha = 0.3f) else Color.Transparent)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onChange(if (selected) null else level) },
                            )
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MoodIcon(level, iconSize = 32.dp)
                        Text(
                            Mood.label(level),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else null,
                            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** 枠の無い入力欄。空のときだけ薄い字で何を書く所かを示し、読み上げには同じ名前を渡す。 */
@Composable
private fun PageField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val style = textStyle.copy(color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                inner()
            }
        },
    )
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
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("タグ(任意)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("写真(任意)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(2.dp).size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
