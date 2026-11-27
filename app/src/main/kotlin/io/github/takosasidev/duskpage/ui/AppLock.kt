package io.github.takosasidev.duskpage.ui

import android.app.Activity
import android.app.KeyguardManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * アプリロックの状態(プロセスに 1 つ)。プロセスが終われば、次は必ず鍵が掛かった所から始まる。
 * アプリが裏へ回ったら掛け直す。ただし、自分で開いた外の画面(写真の選択・カメラ・保存先の選択・
 * 端末の認証)へ出たときは掛け直さない(戻るたびに認証になり、書いている途中の操作が切れるため)。
 */
object AppLock {
    /** 外の画面へ出たと見なす猶予。launch() から onStop までは 1 秒もかからない。 */
    private const val EXTERNAL_GRACE_MS = 3_000L

    /** 外の画面にこれより長くいたら、戻ったときに掛け直す(外の画面のままアプリを離れた場合の備え)。 */
    private const val EXTERNAL_LIMIT_MS = 5 * 60_000L

    var unlocked by mutableStateOf(false)
        private set
    private var autoPrompt = true
    private var externalUntil = 0L
    private var externalSince = 0L

    /** 自分で外の画面を開く直前に呼ぶ。 */
    fun expectExternal() {
        externalUntil = SystemClock.elapsedRealtime() + EXTERNAL_GRACE_MS
    }

    fun unlock() {
        unlocked = true
    }

    /** 鍵を掛けた直後の 1 回だけ、認証の画面を自動で出す(取り消した後に何度も出さない)。 */
    fun consumeAutoPrompt(): Boolean = autoPrompt.also { autoPrompt = false }

    fun onStop(changingConfigurations: Boolean) {
        if (changingConfigurations) return
        val now = SystemClock.elapsedRealtime()
        if (now <= externalUntil) externalSince = now else lock()
    }

    fun onStart() {
        val since = externalSince
        externalSince = 0L
        if (since != 0L && SystemClock.elapsedRealtime() - since > EXTERNAL_LIMIT_MS) lock()
    }

    private fun lock() {
        if (unlocked) autoPrompt = true
        unlocked = false
    }
}

/**
 * アプリロックの門。端末のロック解除の画面(指紋・顔・PIN・パターン)をそのまま使う。
 * BiometricPrompt ではなく KeyguardManager を使うのは、生体認証を登録していない端末でも
 * PIN やパターンで開けられ、締め出されないため。
 *
 * 鍵が掛かっている間も中身は構成に残し、上に不透明な画面を重ねる。中身を外すと、
 * 書いている途中の画面と、写真の選択などの結果の受け取り先が消えてしまう。
 */
@Composable
fun AppLockGate(enabled: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    // 端末に画面ロックが無ければ認証のしようがない。閉じ込めると設定を戻す手段も失うので、通す。
    val locked = enabled && keyguard?.isDeviceSecure == true && !AppLock.unlocked

    val focus = LocalFocusManager.current
    LaunchedEffect(locked) { if (locked) focus.clearFocus() }

    Box(Modifier.fillMaxSize()) {
        // 鍵の下の中身は、読み上げからも隠す。
        Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) { content() }
        if (locked) LockOverlay(keyguard)
    }
}

@Composable
private fun LockOverlay(keyguard: KeyguardManager?) {
    val context = LocalContext.current
    // 保存しない。認証の画面から結果が戻らないまま作り直されても、ボタンが押せないままにならないように。
    var prompting by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        prompting = false
        if (result.resultCode == Activity.RESULT_OK) AppLock.unlock()
    }

    fun prompt() {
        if (prompting) return
        @Suppress("DEPRECATION") // API 29 で非推奨だが、端末の認証をそのまま出せる唯一の手段
        val intent = runCatching {
            keyguard?.createConfirmDeviceCredentialIntent("ロックを解除", "日記を表示するには、端末のロックの解除が必要です")
        }.getOrNull()
        if (intent == null) {
            // 端末の状態が変わって認証を出せなくなった。閉じ込めずに通す。
            AppLock.unlock()
            return
        }
        prompting = true
        AppLock.expectExternal()
        runCatching { launcher.launch(intent) }.onFailure { prompting = false }
    }

    // 画面が前に出たときに 1 回だけ自動で認証を出す。取り消した後は、ボタンで出し直す。
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        if (AppLock.consumeAutoPrompt()) prompt()
        onPauseOrDispose { }
    }

    // 鍵の下の画面を「戻る」で動かさない。
    val toBack: () -> Unit = { (context as? Activity)?.moveTaskToBack(true) }
    BackHandler(onBack = toBack)

    LockContent(prompting) { prompt() }

    // 開いたままのダイアログ(写真の拡大、削除の確認など)は別の窓なので、上の画面では隠れない。
    // 同じ画面を窓としても出して、その上にかぶせる。窓は後から出した物が上に来るので、
    // 裏にいる間に出たダイアログより上になるよう、前に出るたびに出し直す。
    // shortcut: 鍵の画面が前に出ている最中に新しく出たダイアログは、この上に乗る。そこまで塞ぐなら、ダイアログを出す条件の全部に「鍵が開いている」を足す。
    key(resumes) {
        Dialog(
            onDismissRequest = toBack,
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            LockContent(prompting) { prompt() }
        }
    }
}

@Composable
private fun LockContent(prompting: Boolean, onPrompt: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 記号は淡い丸の上に置く(大きな記号だけが浮かないように)
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.padding(30.dp).size(52.dp))
            }
            Text("ロックされています", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            Text(
                "端末のロックを解除すると、日記を表示します。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            Button(onClick = onPrompt, enabled = !prompting, modifier = Modifier.padding(top = 24.dp)) {
                Text("ロックを解除")
            }
        }
    }
}
