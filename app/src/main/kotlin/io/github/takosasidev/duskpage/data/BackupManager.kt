package io.github.takosasidev.duskpage.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.takosasidev.duskpage.core.AutoBackupRule
import io.github.takosasidev.duskpage.core.BackupContent
import io.github.takosasidev.duskpage.core.BackupFormat
import io.github.takosasidev.duskpage.core.BackupParse
import io.github.takosasidev.duskpage.notify.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 取り込みで zip を読んだ結果。パスワードの誤りと、形の合わない中身を区別する。 */
sealed interface BackupReadResult {
    data class Ok(val content: BackupContent, val photoCount: Int) : BackupReadResult
    data object NeedPassword : BackupReadResult
    data class WrongPassword(val message: String) : BackupReadResult
    data class Incompatible(val message: String) : BackupReadResult
    data class Error(val message: String) : BackupReadResult
}

/**
 * バックアップの zip の出し入れ。zip は Zip4j で読み書きする(暗号化は AES-256)。
 * Zip4j は File を求めるので、利用者が選んだ場所(SAF の Uri)とは cacheDir の一時ファイルを挟む。
 * 一時ファイルは平文の日記を含み得るので、成功しても失敗しても必ず消す。
 */
object BackupManager {
    const val MANUAL_PREFIX = "duskpage-backup-"
    const val AUTO_PREFIX = "duskpage-auto-"
    const val ZIP_EXT = ".zip"
    const val ZIP_MIME = "application/zip"

    /** 読んだ zip から取り出した写真の一時置き場。取り込みが確定するまで filesDir には書かない。 */
    private const val PHOTO_STAGING = "restore-photos"

    // 使うたびに今のタイムゾーンを読む(起動中にタイムゾーンを変えても、名前の時刻が端末の時計と合うように)。
    private val stampFmt get() = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").withZone(ZoneId.systemDefault())

    fun manualFileName(at: Instant = Instant.now()) = "$MANUAL_PREFIX${stampFmt.format(at)}$ZIP_EXT"
    fun autoFileName(at: Instant = Instant.now()) = "$AUTO_PREFIX${stampFmt.format(at)}$ZIP_EXT"

    // ---- 書き出し ----

    /** いまのデータを zip にして [uri] に書く。password が空なら暗号化しない。 */
    suspend fun exportToUri(context: Context, uri: Uri, password: String?) = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("export", ZIP_EXT, context.cacheDir)
        try {
            // 先に一時ファイルへ作り切る。ここで失敗しても保存先には何も書いていないので、保存先は消さない
            // (保存の画面で既にあるファイルへの上書きを選ぶと、uri は前のバックアップを指している)。
            zipCurrent(context, temp, password)
            try {
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalStateException("保存先を開けませんでした")
                out.use { target -> temp.inputStream().use { it.copyTo(target) } }
            } catch (e: Exception) {
                // 書き始めた後の失敗。途中まで書いた zip を残さない(残すと「バックアップがある」ように見える)。
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                throw e
            }
        } finally {
            temp.delete()
        }
    }

    /** いまのデータ(記録・タグ・設定・写真)を [target] に zip で書く。 */
    private suspend fun zipCurrent(context: Context, target: File, password: String?) {
        val repo = JournalRepository.get(context)
        val entries = repo.allEntries()
        val tags = repo.allTags()
        // 記録から指されている写真だけを入れる。
        val referenced = entries.flatMap { it.photos }.toSet()
        val photos = PhotoStore.dir(context).listFiles()?.filter { it.name in referenced }.orEmpty()
        val texts = listOf(
            BackupFormat.ENTRY_MANIFEST to BackupFormat.manifest(
                schemaVersion = AppDatabase.VERSION,
                appVersionName = appVersionName(context),
                exportedAt = Instant.now(),
                entryCount = entries.size,
                tagCount = tags.size,
                photoCount = photos.size,
            ),
            BackupFormat.ENTRY_ENTRIES to BackupFormat.entriesCsv(entries),
            BackupFormat.ENTRY_TAGS to BackupFormat.tagsCsv(tags),
            BackupFormat.ENTRY_SETTINGS to BackupFormat.settingsProperties(repo.settingsStore.current()),
        )
        zipTo(target, texts, photos, password)
    }

    private fun zipTo(target: File, texts: List<Pair<String, String>>, photos: List<File>, password: String?) {
        target.delete() // Zip4j は既にあるファイルに足してしまうので、必ず作り直す
        val encrypted = !password.isNullOrEmpty()
        val zip = if (encrypted) ZipFile(target, password!!.toCharArray()) else ZipFile(target)
        // 暗号化の指定は中のファイルごと。写真も同じ指定を通すので、写真だけ平文で入ることはない。
        fun params(name: String) = ZipParameters().apply {
            fileNameInZip = name
            if (encrypted) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }
        zip.use { z ->
            texts.forEach { (name, text) ->
                ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)).use { z.addStream(it, params(name)) }
            }
            photos.forEach { photo ->
                // 1 枚入らなくても、バックアップの全体は失敗にしない。
                runCatching { z.addFile(photo, params(BackupFormat.ENTRY_PHOTOS_DIR + photo.name)) }
            }
        }
    }

    // ---- 読み取り ----

    suspend fun readBackup(context: Context, uri: Uri, password: String?): BackupReadResult =
        withContext(Dispatchers.IO) {
            val temp = File.createTempFile("import", ZIP_EXT, context.cacheDir)
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext BackupReadResult.Error("ファイルを開けませんでした。選び直してください。")
                input.use { src -> FileOutputStream(temp).use { src.copyTo(it) } }
                readBackupFile(context, temp, password)
            } catch (e: SecurityException) {
                BackupReadResult.Error("ファイルを読む許可がありません。もう一度ファイルを選び直してください。")
            } catch (e: Exception) {
                BackupReadResult.Error("ファイルを読めませんでした(${e.javaClass.simpleName})。")
            } finally {
                temp.delete()
            }
        }

    private suspend fun readBackupFile(context: Context, file: File, password: String?): BackupReadResult {
        val encrypted = try {
            ZipFile(file).use { it.isEncrypted }
        } catch (e: Exception) {
            return BackupReadResult.Error("バックアップの zip として読めませんでした。このアプリで書き出した zip を選び直してください。")
        }
        if (encrypted && password.isNullOrEmpty()) return BackupReadResult.NeedPassword

        var photoCount = 0
        val texts: Map<String, String> = try {
            val zip = if (password.isNullOrEmpty()) ZipFile(file) else ZipFile(file, password.toCharArray())
            zip.use { z ->
                val loaded = BackupFormat.TEXT_ENTRIES.mapNotNull { name ->
                    val header = z.getFileHeader(name) ?: return@mapNotNull null
                    name to z.getInputStream(header).use { s -> s.readBytes().toString(Charsets.UTF_8) }
                }.toMap()
                photoCount = extractPhotos(z, stagingDir(context))
                loaded
            }
        } catch (e: ZipException) {
            clearStaging(context)
            // AES はパスワードの照合で止まる。誤ったまま読み進めて壊れたデータを入れない。
            return if (encrypted) {
                BackupReadResult.WrongPassword("パスワードが違います。もう一度入力してください。")
            } else {
                BackupReadResult.Error("バックアップの中身を読めませんでした。")
            }
        } catch (e: Exception) {
            clearStaging(context)
            return BackupReadResult.Error("バックアップの中身を読めませんでした(${e.javaClass.simpleName})。")
        }

        val current = JournalRepository.get(context).settingsStore.current()
        return when (val parsed = BackupFormat.parse(texts, AppDatabase.VERSION, current)) {
            is BackupParse.Ok -> {
                val available = stagingDir(context).list().orEmpty().toSet() + PhotoStore.dir(context).list().orEmpty()
                val warning = BackupFormat.missingPhotosWarning(parsed.content.entries, available)
                BackupReadResult.Ok(parsed.content.copy(warnings = parsed.content.warnings + listOfNotNull(warning)), photoCount)
            }
            is BackupParse.Incompatible -> {
                clearStaging(context)
                BackupReadResult.Incompatible(parsed.message)
            }
        }
    }

    private fun stagingDir(context: Context) = File(context.cacheDir, PHOTO_STAGING)

    /** 取り込みをやめたとき・終えたときに、取り出してあった写真を消す。 */
    fun clearStaging(context: Context) {
        runCatching { stagingDir(context).deleteRecursively() }
    }

    /** 途中で止まって残った一時ファイル(平文の日記を含み得る)を、起動のときに消す。 */
    fun clearTemp(context: Context) {
        runCatching { context.cacheDir.listFiles { f -> f.name.endsWith(ZIP_EXT) }?.forEach { it.delete() } }
        clearStaging(context)
        // 取り込む前の控えは、古くなったら消す(消したはずの記録を、端末の中にいつまでも残さない)。
        // 途中で止まった取り込みの、控えにする前の写しも消す。
        runCatching {
            undoCandidate(context).delete()
            val undo = undoFile(context)
            if (undo.lastModified() < System.currentTimeMillis() - UNDO_KEEP_DAYS * 86_400_000L) undo.parentFile?.deleteRecursively()
        }
    }

    // ---- 取り込む直前の控え(1 つだけ。filesDir に置く。cacheDir は起動のたびに zip を消すので使えない) ----

    const val UNDO_KEEP_DAYS = 7L

    private fun undoFile(context: Context) = File(File(context.filesDir, "restore-undo"), "before-restore.zip")

    /** 入れ替えが済むまでの、控えの候補。済んでから [undoFile] に置き換える。 */
    private fun undoCandidate(context: Context) = File(undoFile(context).parentFile, "before-restore.zip.tmp")

    /** 控えを取った日時。控えが無ければ null。 */
    fun undoTime(context: Context): Instant? =
        undoFile(context).takeIf { it.isFile }?.let { Instant.ofEpochMilli(it.lastModified()) }

    /** 控えを、バックアップの zip と同じ道筋で読む(この後の確認と入れ替えも同じ)。 */
    suspend fun readUndo(context: Context): BackupReadResult = withContext(Dispatchers.IO) {
        runCatching { readBackupFile(context, undoFile(context), null) }
            .getOrElse { BackupReadResult.Error("控えを読めませんでした(${it.javaClass.simpleName})。") }
    }

    /**
     * いまのデータを控えの候補に書いて返す。記録が 1 件も無ければ null(前の控えを空で上書きしない)。
     * 前の控えにはまだ触らない。入れ替えが失敗したときに前の控え(控えから戻す途中なら、戻したい中身そのもの)を失わないため。
     */
    private suspend fun writeUndoCandidate(context: Context): File? {
        if (JournalRepository.get(context).allEntries().isEmpty()) return null
        val candidate = undoCandidate(context)
        candidate.parentFile?.mkdirs()
        try {
            zipCurrent(context, candidate, null)
        } catch (e: Exception) {
            candidate.delete()
            throw e
        }
        return candidate
    }

    /** zip の中の写真を一時置き場に取り出す。名前は [BackupFormat.photoEntryName] を通った物だけを使う。 */
    private fun extractPhotos(zip: ZipFile, staging: File): Int {
        staging.deleteRecursively()
        staging.mkdirs()
        var count = 0
        zip.fileHeaders.forEach { header ->
            val name = BackupFormat.photoEntryName(header.fileName) ?: return@forEach
            val out = File(staging, name)
            runCatching {
                zip.getInputStream(header).use { input -> FileOutputStream(out).use { input.copyTo(it) } }
                count++
            }.onFailure {
                // 途中までの写真を残さない(残すと、端末にある同じ名前の無事な写真を、欠けた写真で上書きする)。
                out.delete()
            }
        }
        return count
    }

    /**
     * いまのデータを消して、読んだ中身に入れ替える。記録とタグは 1 つのトランザクションで入れ替わる。
     * 写真は付け足しの情報なので、1 枚移せなくても記録の取り込みは成り立たせる。
     * 失敗して例外になったときは、いまの記録は元のまま残っている。
     */
    suspend fun restore(context: Context, content: BackupContent) = withContext(Dispatchers.IO) {
        val repo = JournalRepository.get(context)
        // 入れ替える前に、いまの状態を写す。写せないなら入れ替えない(戻せない入れ替えをしない)。
        val candidate = try {
            writeUndoCandidate(context)
        } catch (e: Exception) {
            clearStaging(context)
            throw e
        }

        try {
            // 写真を先に置く(名前は写真を足すたびに作る乱数なので、いまの写真とぶつからない。同じ名前なら同じ写真)。
            // DB を先に入れ替えると、その直後にアプリが止められたとき、新しい記録が指す写真が一時置き場にしか無く、
            // 次の起動の掃除で消えてしまう。
            val target = PhotoStore.dir(context)
            stagingDir(context).listFiles()?.forEach { src ->
                runCatching {
                    val dst = File(target, src.name)
                    if (!src.renameTo(dst)) src.inputStream().use { input -> FileOutputStream(dst).use { input.copyTo(it) } }
                }
            }
            clearStaging(context)
            try {
                repo.replaceAll(content.entries, content.tags)
            } finally {
                // 成功したら入れ替わった古い写真を、失敗したら先に置いた新しい写真を消す
                // (どちらも「いまの記録が指していない写真」)。
                runCatching { repo.pruneOrphanPhotos() }
            }
        } catch (e: Exception) {
            clearStaging(context)
            candidate?.delete()
            throw e
        }
        // 入れ替えが済んだので、写しを控えにする(同じフォルダの中の名前の付け替え)。
        candidate?.let { runCatching { check(it.renameTo(undoFile(context))) } }
        runCatching { repo.settingsStore.update { content.settings } }
        // 取り込んだ設定でリマインダーが有効なら、この端末にも仕込み直す。
        runCatching { ReminderScheduler.sync(context) }
        Unit
    }

    // ---- 保存先のフォルダ(androidx.documentfile を足さず、DocumentsContract を直接使う) ----

    fun persistTree(context: Context, treeUri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        true
    }.getOrDefault(false)

    /** 許可が生きていて、実際に中を読めるか。フォルダを動かされると、許可は残ったまま読むのだけ失敗する。 */
    fun hasTreeAccess(context: Context, treeUri: Uri): Boolean {
        val granted = context.contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }
        if (!granted) return false
        return runCatching { listChildren(context, treeUri); true }.getOrDefault(false)
    }

    fun treeDisplayName(context: Context, treeUri: Uri): String? = runCatching {
        context.contentResolver.query(
            DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri)),
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private suspend fun exportToTree(context: Context, treeUri: Uri, fileName: String, password: String?) {
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        val target = DocumentsContract.createDocument(context.contentResolver, parent, ZIP_MIME, fileName)
            ?: throw IllegalStateException("保存先のフォルダにファイルを作れませんでした")
        try {
            exportToUri(context, target, password)
        } catch (e: Exception) {
            // ここで作ったファイルなので、空でも途中まででも消す。残すと、古い物を消すときに数に入り、読める zip の方が消える。
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            throw e
        }
    }

    /** フォルダの中のファイル(Uri と名前)。読めなければ例外。 */
    private fun listChildren(context: Context, treeUri: Uri): List<Pair<Uri, String>> {
        val cursor = context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri)),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        ) ?: throw IllegalStateException("フォルダを読めません")
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id) to name)
                }
            }
        }
    }

    private fun pruneAutoBackups(context: Context, treeUri: Uri, keepCount: Int) {
        val children = runCatching { listChildren(context, treeUri) }.getOrDefault(emptyList())
        val victims = AutoBackupRule.victims(children.map { it.second }, AUTO_PREFIX, keepCount).toSet()
        children.filter { it.second in victims }.forEach { (uri, _) ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        }
    }

    // ---- 自動バックアップ(起動時に確かめる方式。常駐の仕事は登録しない) ----

    const val ERR_NO_FOLDER = "自動バックアップができませんでした。保存先のフォルダが決まっていません。"
    const val ERR_NO_ACCESS =
        "自動バックアップができませんでした。保存先のフォルダを使えません(動かしたか消した可能性があります)。選び直してください。"

    /** 起動のたびに 1 回呼ぶ。間隔が過ぎていれば書き出す。失敗は黙らせず、バックアップの画面に出す文を残す。 */
    suspend fun runAutoBackupIfDue(context: Context) = withContext(Dispatchers.IO) {
        val store = JournalRepository.get(context).settingsStore
        val settings = store.current()
        val now = Instant.now()
        if (!AutoBackupRule.isDue(settings.autoBackupEnabled, settings.lastAutoBackupAt, now, settings.autoBackupIntervalDays)) {
            return@withContext
        }
        val local = store.currentLocal()
        val error: String? = run {
            val treeUri = local.backupTreeUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return@run ERR_NO_FOLDER
            if (!hasTreeAccess(context, treeUri)) return@run ERR_NO_ACCESS
            try {
                exportToTree(context, treeUri, autoFileName(now), local.autoBackupPassword)
                // 間隔を何回分も過ぎていても、次の基準は「いま」。起動 1 回につき 1 個だけ作る。
                store.update { it.copy(lastAutoBackupAt = now) }
                pruneAutoBackups(context, treeUri, settings.autoBackupKeepCount)
                null
            } catch (e: Exception) {
                "自動バックアップができませんでした(${e.javaClass.simpleName})。保存先を確かめてください。"
            }
        }
        store.updateLocal { it.copy(lastAutoBackupError = error) }
    }

    private fun appVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "unknown"
}
