package io.github.takosasidev.duskpage.data

import android.content.Context
import androidx.room.withTransaction
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.EntryRules
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.Tag
import io.github.takosasidev.duskpage.core.Tags
import io.github.takosasidev.duskpage.widget.StreakWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/** 画面が触る唯一のデータの入口。DAO と DataStore を隠す。集計は :core の関数が行う。 */
class JournalRepository private constructor(private val appContext: Context) {

    private val db = AppDatabase.get(appContext)
    private val entryDao = db.entryDao()
    private val tagDao = db.tagDao()
    val settingsStore = SettingsStore(appContext)

    val entries: Flow<List<JournalEntry>> = entryDao.observeAll().map { list -> list.map { it.toModel() } }
    val tags: Flow<List<Tag>> = tagDao.observeAll().map { list -> list.map { it.toModel() } }
    val settings: Flow<AppSettings> = settingsStore.settings

    suspend fun allEntries(): List<JournalEntry> = entryDao.getAll().map { it.toModel() }
    suspend fun allTags(): List<Tag> = tagDao.getAll().map { it.toModel() }
    suspend fun getEntry(id: Long): JournalEntry? = entryDao.getById(id)?.toModel()

    suspend fun entryDates(): Set<LocalDate> =
        entryDao.dates().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

    /** id が 0 なら新しく作り、そうでなければ書き換える。編集で外した写真は実体も消す。 */
    suspend fun saveEntry(entry: JournalEntry): Long {
        val now = Instant.now()
        val clean = entry.copy(title = EntryRules.normalizeTitle(entry.title), updatedAt = now)
        val id = if (clean.id == 0L) {
            entryDao.insert(clean.copy(createdAt = now).toEntity())
        } else {
            val removed = entryDao.getById(clean.id)?.toModel()?.photos.orEmpty() - clean.photos.toSet()
            entryDao.update(clean.toEntity())
            if (removed.isNotEmpty()) PhotoStore.delete(appContext, removed)
            clean.id
        }
        StreakWidget.refresh(appContext)
        return id
    }

    /** 行だけ消すと写真が端末に残り続けるので、実体も消す。確認のダイアログは呼ぶ側が出す。 */
    suspend fun deleteEntry(id: Long) {
        val photos = entryDao.getById(id)?.toModel()?.photos.orEmpty()
        entryDao.deleteById(id)
        if (photos.isNotEmpty()) PhotoStore.delete(appContext, photos)
        StreakWidget.refresh(appContext)
    }

    /** 同じ名前のタグがあればそれを返す(表記ゆれで増やさない)。名前が空なら null。 */
    suspend fun addTag(name: String, colorArgb: Int): Tag? {
        val clean = Tags.normalizeName(name)
        if (clean.isEmpty()) return null
        Tags.findByName(allTags(), clean)?.let { return it }
        val id = tagDao.insert(TagEntity(name = clean, colorArgb = colorArgb))
        return Tag(id, clean, colorArgb)
    }

    suspend fun updateTag(tag: Tag) {
        val clean = Tags.normalizeName(tag.name)
        if (clean.isNotEmpty()) tagDao.update(tag.copy(name = clean).toEntity())
    }

    /** タグを消すときは、記録に残る ID も外す(残すと、後で同じ ID のタグを作ったときに勝手に付く)。 */
    suspend fun deleteTag(id: Long) = db.withTransaction {
        val touched = entryDao.getAll().map { it.toModel() }.filter { id in it.tagIds }
        entryDao.updateAll(touched.map { it.copy(tagIds = it.tagIds - id).toEntity() })
        tagDao.deleteById(id)
    }

    suspend fun pruneOrphanPhotos() {
        PhotoStore.pruneOrphans(appContext, allEntries().flatMap { it.photos }.toSet())
    }

    /** バックアップの取り込み用。途中で失敗したら元のまま残るよう、1 つのトランザクションで入れ替える。 */
    suspend fun replaceAll(entries: List<JournalEntry>, tags: List<Tag>) {
        db.withTransaction {
            entryDao.deleteAll()
            tagDao.deleteAll()
            tagDao.insertAll(tags.map { it.toEntity() })
            entryDao.insertAll(entries.map { it.toEntity() })
        }
        StreakWidget.refresh(appContext)
    }

    companion object {
        @Volatile
        private var instance: JournalRepository? = null

        fun get(context: Context): JournalRepository = instance ?: synchronized(this) {
            instance ?: JournalRepository(context.applicationContext).also { instance = it }
        }
    }
}
