package io.github.takosasidev.duskpage.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import io.github.takosasidev.duskpage.core.JournalEntry
import io.github.takosasidev.duskpage.core.ListCodec
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.Tag
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/**
 * 日付は ISO の文字("2026-11-25")で持つ。辞書順がそのまま日付順になり、DB を覗いたときも読める。
 * タグの ID と写真の名前は、JSON の配列の形の文字で 1 列に入れる([ListCodec])。
 */
@Entity(tableName = "journal_entry", indices = [Index("date")])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String,
    val title: String?,
    val body: String,
    val moodLevel: Int?,
    val tagIds: String,
    /** 写真のファイル名の並び。実体は filesDir/photos/ にある。 */
    val photoUris: String?,
    val promptUsedId: Long?,
    val createdAtEpochMilli: Long,
    val updatedAtEpochMilli: Long,
)

@Entity(tableName = "tag")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorArgb: Int,
)

fun EntryEntity.toModel(): JournalEntry = JournalEntry(
    id = id,
    // 壊れた日付で一覧ごと落とさない。読めなければ作成日に寄せる。
    date = runCatching { LocalDate.parse(date) }.getOrElse { LocalDate.ofEpochDay(createdAtEpochMilli / 86_400_000L) },
    title = title,
    body = body,
    moodLevel = Mood.valid(moodLevel),
    tagIds = ListCodec.decodeIds(tagIds),
    photos = ListCodec.decodeNames(photoUris),
    promptUsedId = promptUsedId,
    createdAt = Instant.ofEpochMilli(createdAtEpochMilli),
    updatedAt = Instant.ofEpochMilli(updatedAtEpochMilli),
)

fun JournalEntry.toEntity(): EntryEntity = EntryEntity(
    id = id,
    date = date.toString(),
    title = title,
    body = body,
    moodLevel = Mood.valid(moodLevel),
    tagIds = ListCodec.encodeIds(tagIds),
    photoUris = photos.takeIf { it.isNotEmpty() }?.let(ListCodec::encodeNames),
    promptUsedId = promptUsedId,
    createdAtEpochMilli = createdAt.toEpochMilli(),
    updatedAtEpochMilli = updatedAt.toEpochMilli(),
)

fun TagEntity.toModel(): Tag = Tag(id, name, colorArgb)
fun Tag.toEntity(): TagEntity = TagEntity(id, name, colorArgb)

/** 集計と絞り込みは :core の関数で行うので、DAO は素直な出し入れだけを持つ。 */
@Dao
interface EntryDao {
    @Query("SELECT * FROM journal_entry ORDER BY date DESC, createdAtEpochMilli DESC")
    fun observeAll(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM journal_entry ORDER BY date DESC, createdAtEpochMilli DESC")
    suspend fun getAll(): List<EntryEntity>

    @Query("SELECT * FROM journal_entry WHERE id = :id")
    suspend fun getById(id: Long): EntryEntity?

    @Query("SELECT DISTINCT date FROM journal_entry")
    suspend fun dates(): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: EntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<EntryEntity>)

    @Update
    suspend fun update(entry: EntryEntity)

    @Update
    suspend fun updateAll(entries: List<EntryEntity>)

    @Query("DELETE FROM journal_entry WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM journal_entry")
    suspend fun deleteAll()
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tag ORDER BY name")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tag ORDER BY name")
    suspend fun getAll(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<TagEntity>)

    @Update
    suspend fun update(tag: TagEntity)

    @Query("DELETE FROM tag WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tag")
    suspend fun deleteAll()
}

/**
 * 版を上げるときは、必ず [MIGRATIONS] に Migration を足し、app/schemas/ にできた JSON を commit する。
 * fallbackToDestructiveMigration() は使わない(更新で日記が黙って消えるため)。
 */
@Database(entities = [EntryEntity::class, TagEntity::class], version = AppDatabase.VERSION, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun tagDao(): TagDao

    companion object {
        const val VERSION = 1
        const val NAME = "duskpage.db"

        /** 版 1 が最初なので、まだ空。 */
        val MIGRATIONS: Array<Migration> = arrayOf()

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
                .also { instance = it }
        }
    }
}
