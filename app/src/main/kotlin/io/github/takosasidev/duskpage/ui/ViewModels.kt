package io.github.takosasidev.duskpage.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.EntryRules
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.data.JournalRepository
import io.github.takosasidev.duskpage.data.LocalState
import io.github.takosasidev.duskpage.data.PhotoStore
import io.github.takosasidev.duskpage.notify.ReminderScheduler
import io.github.takosasidev.duskpage.widget.StreakWidget
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/**
 * 画面の全体で共有する状態(Activity に 1 つ)。値が null の間は「まだ読めていない」。
 * 集計と絞り込みは、各画面が :core の関数に渡して求める。
 */
class JournalViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = JournalRepository.get(app)
    private val started = SharingStarted.WhileSubscribed(5_000)

    val entries: StateFlow<List<JournalEntry>?> = repo.entries.stateIn(viewModelScope, started, null)
    val tags: StateFlow<List<Tag>> = repo.tags.stateIn(viewModelScope, started, emptyList())
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, started, null)
    val local: StateFlow<LocalState?> = repo.settingsStore.local.stateIn(viewModelScope, started, null)

    /** 画面を離れても途中で止めたくない処理(書き出し・取り込み)を、この ViewModel の寿命で走らせる。 */
    fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) = launch {
        repo.settingsStore.update(block)
        ReminderScheduler.sync(getApplication())
        // ウィジェットはアプリの配色を使うので、テーマの色を変えたら描き直す。
        StreakWidget.refresh(getApplication())
    }

    fun updateLocal(block: (LocalState) -> LocalState) = launch { repo.settingsStore.updateLocal(block) }

    fun addTag(name: String, colorArgb: Int, onAdded: (Tag) -> Unit = {}) = launch {
        repo.addTag(name, colorArgb)?.let(onAdded)
    }

    fun updateTag(tag: Tag) = launch { repo.updateTag(tag) }
    fun deleteTag(id: Long) = launch { repo.deleteTag(id) }
}

/** 編集の途中の中身。 */
data class Draft(
    val id: Long = 0L,
    val date: LocalDate,
    val title: String = "",
    val body: String = "",
    val mood: Int? = null,
    val tagIds: List<Long> = emptyList(),
    val photos: List<String> = emptyList(),
    val promptUsedId: Long? = null,
    val createdAt: Instant = Instant.EPOCH,
)

/**
 * 記録を書く画面の状態(画面ごとに 1 つ)。画面の回転では残る。
 * shortcut: アプリが裏で終了させられると、保存していない下書きは消える。困るようになったら下書きを DB に置く。
 */
class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = JournalRepository.get(app)

    /** null の間は読み込み中。 */
    var draft by mutableStateOf<Draft?>(null)
        private set
    private var original: Draft? = null

    var importing by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    /** 取り込めなかった写真があったときの知らせ。画面が出したら null に戻す。 */
    var message by mutableStateOf<String?>(null)

    /** 「別の質問」を押した回数。 */
    var promptSkip by mutableIntStateOf(0)

    /** この編集の間に足した写真。保存せずにやめたら、実体を消す。 */
    private val addedPhotos = mutableSetOf<String>()

    val isNew: Boolean get() = draft?.id == 0L
    val dirty: Boolean get() = draft != original
    val canSave: Boolean
        get() = draft?.let { EntryRules.hasContent(it.title, it.body, it.mood, it.photos.size) } == true && !importing

    fun load(entryId: Long, initialDate: LocalDate) {
        if (draft != null) return
        viewModelScope.launch {
            val loaded = repo.getEntry(entryId)?.let { e ->
                Draft(e.id, e.date, e.title.orEmpty(), e.body, e.moodLevel, e.tagIds, e.photos, e.promptUsedId, e.createdAt)
            } ?: Draft(date = initialDate)
            original = loaded
            draft = loaded
        }
    }

    fun edit(block: (Draft) -> Draft) {
        draft = draft?.let(block)
    }

    fun addPhotos(uris: List<Uri>, fromCamera: Boolean = false) {
        if (uris.isEmpty()) return
        importing = true
        viewModelScope.launch {
            val names = uris.mapNotNull { PhotoStore.save(getApplication(), it) }
            if (fromCamera) PhotoStore.clearCameraTemp(getApplication())
            addedPhotos += names
            edit { it.copy(photos = it.photos + names) }
            if (names.size < uris.size) message = "読み込めない写真がありました(${uris.size - names.size} 枚)"
            importing = false
        }
    }

    fun removePhoto(name: String) {
        edit { it.copy(photos = it.photos - name) }
        // 保存済みの写真は、保存を押すまで消さない(やめたときに元へ戻せるように)。
        if (addedPhotos.remove(name)) viewModelScope.launch { PhotoStore.delete(getApplication(), listOf(name)) }
    }

    fun save() {
        val d = draft ?: return
        if (!canSave || done) return
        viewModelScope.launch {
            repo.saveEntry(
                JournalEntry(
                    id = d.id,
                    date = d.date,
                    title = d.title,
                    body = d.body,
                    moodLevel = d.mood,
                    tagIds = d.tagIds,
                    photos = d.photos,
                    promptUsedId = d.promptUsedId,
                    createdAt = d.createdAt,
                ),
            )
            addedPhotos.clear()
            done = true
        }
    }

    fun delete() {
        val d = draft ?: return
        viewModelScope.launch {
            if (d.id != 0L) repo.deleteEntry(d.id)
            PhotoStore.delete(getApplication(), addedPhotos.toList())
            addedPhotos.clear()
            done = true
        }
    }

    /** 保存せずにやめる。この編集で足した写真の実体を消す。 */
    fun discard() {
        val orphans = addedPhotos.toList()
        addedPhotos.clear()
        viewModelScope.launch {
            PhotoStore.delete(getApplication(), orphans)
            done = true
        }
    }
}
