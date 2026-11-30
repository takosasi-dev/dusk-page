@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.takosasidev.duskpage.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.BackupFormat
import io.github.takosasidev.duskpage.data.BackupManager
import io.github.takosasidev.duskpage.data.BackupReadResult
import io.github.takosasidev.duskpage.data.LocalState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val stampFmt = DateTimeFormatter.ofPattern("yyyy/M/d H:mm").withZone(ZoneId.systemDefault())

/** 入力を画面に出さないパスワードの欄。目のボタンで見える・見えないを切り替える。 */
@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "パスワードを隠す" else "パスワードを見せる",
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 取り込む zip のパスワードを聞くダイアログ。見た目だけを受け持ち、読む処理は呼ぶ側が持つ。 */
@Composable
internal fun PasswordAskDialog(
    message: String,
    password: String,
    onPasswordChange: (String) -> Unit,
    openEnabled: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
        title = { Text("パスワード") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message)
                PasswordField(password, "パスワード", onPasswordChange)
            }
        },
        confirmButton = { TextButton(enabled = openEnabled, onClick = onOpen) { Text("開く") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる") } },
    )
}

/** まとまりの頭の説明。丸いアイコンと説明の文を並べる。 */
@Composable
private fun SectionHead(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LeadingIcon(icon)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}

/**
 * バックアップ。zip への書き出し、zip からの取り込み、起動時に確かめる自動バックアップ。
 * 書き出しと取り込みは、画面を離れても途中で止まらないよう、共有の ViewModel の寿命で走らせる。
 * パスワードは画面の状態として保存しない(回転で消えるが、端末の保存領域に残さない方を選んだ)。
 */
@Composable
fun BackupScreen(vm: JournalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val settings = vm.settings.collectAsStateWithLifecycle().value ?: AppSettings()
    val localOrNull = vm.local.collectAsStateWithLifecycle().value
    val local = localOrNull ?: LocalState()
    val currentCount = vm.entries.collectAsStateWithLifecycle().value?.size ?: 0

    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var passwordAsk by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<BackupReadResult.Ok?>(null) }
    // 設定が読めてから 1 回だけ初期値を入れる。入力のたびに保存し、欄は手元の値で動かす。
    var autoPassword by remember(localOrNull != null) { mutableStateOf(local.autoBackupPassword.orEmpty()) }

    // 取り込む直前の状態の控え(あれば、取った日時)。取り込みが終わるたびに見直す。
    var undoAt by remember { mutableStateOf<Instant?>(null) }
    LaunchedEffect(busy) { undoAt = withContext(Dispatchers.IO) { BackupManager.undoTime(context) } }

    /** uri が null なら、取り込む直前の控えを読む。 */
    fun read(uri: Uri?, pw: String?) {
        busy = true
        vm.launch {
            val result = if (uri != null) BackupManager.readBackup(context, uri, pw) else BackupManager.readUndo(context)
            busy = false
            when (result) {
                is BackupReadResult.Ok -> {
                    passwordAsk = null
                    pending = result
                }
                BackupReadResult.NeedPassword -> passwordAsk = "このバックアップにはパスワードが掛かっています。"
                is BackupReadResult.WrongPassword -> passwordAsk = result.message
                is BackupReadResult.Incompatible -> {
                    passwordAsk = null
                    notice = result.message
                }
                is BackupReadResult.Error -> {
                    passwordAsk = null
                    notice = result.message
                }
            }
        }
    }

    // 保存先を選んでいる間にアプリが裏で終了させられると、入力したパスワードは消える。
    // そのまま進むと「暗号化したつもりの平文」ができるので、暗号化するつもりだったかだけを覚えておき、食い違えばやめる。
    var wantEncrypted by rememberSaveable { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupManager.ZIP_MIME)) { uri ->
        if (uri != null && wantEncrypted && password.isEmpty()) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            notice = "パスワードが消えたため、書き出しをやめました。もう一度パスワードを入れてお試しください。"
        } else if (uri != null) {
            busy = true
            vm.launch {
                val ok = runCatching { BackupManager.exportToUri(context, uri, password) }.isSuccess
                busy = false
                notice = if (ok) "書き出しました。" else "書き出せませんでした。保存先を確かめて、もう一度お試しください。"
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importUri = uri
            importPassword = ""
            read(uri, null)
        }
    }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            if (BackupManager.persistTree(context, uri)) {
                vm.updateLocal { it.copy(backupTreeUri = uri.toString(), lastAutoBackupError = null) }
            } else {
                notice = "このフォルダは使えませんでした。別のフォルダを選んでください。"
            }
        }
    }

    var folderName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(local.backupTreeUri) {
        folderName = local.backupTreeUri?.let { text ->
            withContext(Dispatchers.IO) { BackupManager.treeDisplayName(context, Uri.parse(text)) } ?: "(名前を読めません)"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("バックアップ") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp))
            val hint = MaterialTheme.typography.bodySmall
            val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
            // まとまりの中の 1 段。余白をそろえる
            val inset = Modifier.padding(16.dp)

            Group("zip に書き出す", {
                Column(inset, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHead(Icons.Outlined.Archive, "記録・タグ・設定・写真の全部を 1 つの zip にします。日記はこの端末にしか無いので、ときどき書き出しておくと安心です。")
                    PasswordField(password, "パスワード(おすすめ)") { password = it }
                    val advice = BackupFormat.passwordAdvice(password)
                    Text(
                        advice ?: "パスワードを掛けて書き出します(AES-256)。忘れると、この zip は開けません。",
                        style = hint,
                        color = if (advice != null) MaterialTheme.colorScheme.error else hintColor,
                    )
                    Button(
                        enabled = !busy,
                        onClick = {
                            wantEncrypted = password.isNotEmpty()
                            AppLock.expectExternal()
                            runCatching { create.launch(BackupManager.manualFileName()) }
                                .onFailure { notice = "保存先を選ぶ画面を開けませんでした。" }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (password.isEmpty()) "パスワードなしで書き出す" else "書き出す") }
                }
            })

            Group("zip から取り込む", {
                Column(inset, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHead(Icons.Outlined.Unarchive, "このアプリで書き出した zip を読み、いまの記録を全部置き換えます(足し合わせではありません)。")
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            AppLock.expectExternal()
                            runCatching { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                                .onFailure { notice = "ファイルを選ぶ画面を開けませんでした。" }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("zip を選ぶ") }
                    undoAt?.let { at ->
                        Text(
                            "前に取り込んだときの、置き換える直前の記録を、この端末の中に控えてあります" +
                                "(${stampFmt.format(at)} の時点。${BackupManager.UNDO_KEEP_DAYS} 日たつと消えます)。",
                            style = hint,
                            color = hintColor,
                        )
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { read(null, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("取り込む前の状態に戻す") }
                    }
                }
            })

            Group(
                "自動バックアップ",
                {
                    SwitchRow(
                        "自動でバックアップする",
                        "アプリを開いたときに、前回から決めた日数がたっていれば書き出します(開かない間は動きません)",
                        settings.autoBackupEnabled,
                        icon = Icons.Outlined.Backup,
                    ) { on -> vm.updateSettings { it.copy(autoBackupEnabled = on) } }
                },
                {
                    Column(inset, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("保存先: ${folderName ?: "まだ決まっていません"}", style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(
                            onClick = {
                                AppLock.expectExternal()
                                runCatching { pickTree.launch(null) }.onFailure { notice = "フォルダを選ぶ画面を開けませんでした。" }
                            },
                        ) { Text("保存先のフォルダを選ぶ") }
                    }
                },
                {
                    Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("間隔", style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 7, 14, 30).forEach { days ->
                                FilterChip(
                                    selected = settings.autoBackupIntervalDays == days,
                                    onClick = { vm.updateSettings { it.copy(autoBackupIntervalDays = days) } },
                                    label = { Text("$days 日ごと") },
                                )
                            }
                        }
                        Text("残す数(古い物から消します)", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 5, 10).forEach { keep ->
                                FilterChip(
                                    selected = settings.autoBackupKeepCount == keep,
                                    onClick = { vm.updateSettings { it.copy(autoBackupKeepCount = keep) } },
                                    label = { Text("$keep 個") },
                                )
                            }
                        }
                    }
                },
                {
                    Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PasswordField(autoPassword, "自動バックアップのパスワード") { text ->
                            autoPassword = text
                            vm.updateLocal { it.copy(autoBackupPassword = text) }
                        }
                        Text(
                            if (autoPassword.isEmpty()) {
                                "パスワードが空なので、自動バックアップは暗号化されません。保存先のフォルダを見られる人は、日記を読めます。"
                            } else {
                                "このパスワードで暗号化します。パスワードはこの端末の中(アプリの専用領域)に保存され、バックアップの zip には入りません。"
                            },
                            style = hint,
                            color = if (autoPassword.isEmpty()) MaterialTheme.colorScheme.error else hintColor,
                        )
                    }
                },
            )
            val last = settings.lastAutoBackupAt
            GroupNote("前回の自動バックアップ: ${last?.let(stampFmt::format) ?: "まだありません"}")
            local.lastAutoBackupError?.let { GroupNote(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    passwordAsk?.let { message ->
        PasswordAskDialog(
            message = message,
            password = importPassword,
            onPasswordChange = { importPassword = it },
            openEnabled = !busy && importPassword.isNotEmpty(),
            onOpen = { importUri?.let { read(it, importPassword) } },
            onDismiss = { passwordAsk = null },
        )
    }

    pending?.let { result ->
        val content = result.content
        val cancel: () -> Unit = {
            BackupManager.clearStaging(context)
            pending = null
        }
        ConfirmDialog(
            icon = Icons.Outlined.Unarchive,
            title = "この内容で置き換えますか?",
            confirmLabel = "置き換える",
            dismissLabel = "やめる",
            destructive = true,
            confirmEnabled = !busy,
            onConfirm = {
                pending = null
                busy = true
                vm.launch {
                    val ok = runCatching { BackupManager.restore(context, content) }.isSuccess
                    busy = false
                    notice = if (ok) {
                        "取り込みました(記録 ${content.entries.size} 件)。"
                    } else {
                        "取り込めませんでした。いまの記録は元のまま残っています。"
                    }
                }
            },
            onDismiss = cancel,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "バックアップ: 記録 ${content.entries.size} 件、タグ ${content.tags.size} 個、写真 ${result.photoCount} 枚" +
                        (content.exportedAt?.let { "(${stampFmt.format(it)} に書き出し)" } ?: ""),
                )
                Text(
                    "いまこの端末にある記録 $currentCount 件は消えて、バックアップの内容に置き換わります。" +
                        "置き換える直前の状態は、この端末の中に ${BackupManager.UNDO_KEEP_DAYS} 日間だけ控えます。",
                    color = MaterialTheme.colorScheme.error,
                )
                content.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } },
        )
    }
}
