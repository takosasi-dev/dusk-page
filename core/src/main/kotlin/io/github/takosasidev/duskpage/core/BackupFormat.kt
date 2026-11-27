package io.github.takosasidev.duskpage.core

import java.io.StringReader
import java.io.StringWriter
import java.time.Instant
import java.time.LocalDate
import java.util.Properties

/** RFC4180 の CSV。本文は改行・カンマ・引用符を含むので、必ずここを通す。 */
object Csv {
    const val EOL = "\r\n"

    fun escape(field: String?): String {
        val value = field ?: return ""
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || value != value.trim()
        return if (needsQuote) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    fun row(fields: List<String?>): String = fields.joinToString(",", postfix = EOL, transform = ::escape)

    /** 引用符の中の改行はそのまま値に残す。 */
    fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var started = false

        fun endRow() {
            fields.add(field.toString())
            field.setLength(0)
            rows.add(fields)
            fields = mutableListOf()
            started = false
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            started = true
            when {
                inQuotes -> when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                        field.append('"'); i++
                    }
                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    fields.add(field.toString()); field.setLength(0)
                }
                c == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                    endRow()
                }
                c == '\n' -> endRow()
                else -> field.append(c)
            }
            i++
        }
        if (started) endRow()
        return rows
    }
}

/** バックアップの zip から読んだ中身。 */
data class BackupContent(
    val entries: List<JournalEntry>,
    val tags: List<Tag>,
    val settings: AppSettings,
    val exportedAt: Instant?,
    val appVersionName: String?,
    /** 取り込む前に利用者へ見せる注意(件数が合わない等)。 */
    val warnings: List<String>,
)

sealed interface BackupParse {
    data class Ok(val content: BackupContent) : BackupParse

    /** 取り込んではいけない中身。message はそのまま画面に出せる文。 */
    data class Incompatible(val message: String) : BackupParse
}

/**
 * バックアップの zip の中身の形。
 *
 * ```
 * manifest.properties   schemaVersion / appVersionName / exportedAt / entryCount / tagCount / photoCount
 * entries.csv           id,date,title,body,moodLevel,tagIds,photos,promptUsedId,createdAt,updatedAt
 * tags.csv              id,name,colorArgb
 * settings.properties   設定(この端末だけの物は入れない)
 * photos/<名前>.jpg     添付写真
 * ```
 */
object BackupFormat {
    const val ENTRY_MANIFEST = "manifest.properties"
    const val ENTRY_ENTRIES = "entries.csv"
    const val ENTRY_TAGS = "tags.csv"
    const val ENTRY_SETTINGS = "settings.properties"
    const val ENTRY_PHOTOS_DIR = "photos/"
    val TEXT_ENTRIES = listOf(ENTRY_MANIFEST, ENTRY_ENTRIES, ENTRY_TAGS, ENTRY_SETTINGS)

    const val KEY_SCHEMA_VERSION = "schemaVersion"
    const val KEY_APP_VERSION = "appVersionName"
    const val KEY_EXPORTED_AT = "exportedAt"
    const val KEY_ENTRY_COUNT = "entryCount"
    const val KEY_TAG_COUNT = "tagCount"
    const val KEY_PHOTO_COUNT = "photoCount"

    const val MIN_PASSWORD = 8

    private val ENTRY_HEADER = listOf(
        "id", "date", "title", "body", "moodLevel", "tagIds", "photos", "promptUsedId", "createdAt", "updatedAt",
    )
    private val TAG_HEADER = listOf("id", "name", "colorArgb")

    // ---- manifest ----

    fun manifest(
        schemaVersion: Int,
        appVersionName: String,
        exportedAt: Instant,
        entryCount: Int,
        tagCount: Int,
        photoCount: Int,
    ): String = writeProperties(
        Properties().apply {
            setProperty(KEY_SCHEMA_VERSION, schemaVersion.toString())
            setProperty(KEY_APP_VERSION, appVersionName)
            setProperty(KEY_EXPORTED_AT, exportedAt.toString())
            setProperty(KEY_ENTRY_COUNT, entryCount.toString())
            setProperty(KEY_TAG_COUNT, tagCount.toString())
            setProperty(KEY_PHOTO_COUNT, photoCount.toString())
        },
        "DuskPage backup manifest",
    )

    /**
     * 問題が無ければ null、あれば画面に出す文を返す。
     * 新しい版のアプリで作った物は読まない。古い版の物は読む(列を名前で引くので、
     * 後から増えた列が無いだけで済む。ここで弾くと、更新したとたんに手元のバックアップが全部使えなくなる)。
     */
    fun validateManifest(manifestText: String?, supportedSchemaVersion: Int): String? {
        if (manifestText == null) {
            return "バックアップに $ENTRY_MANIFEST が入っていません。このアプリで書き出した zip を選び直してください。"
        }
        val version = readProperties(manifestText).getProperty(KEY_SCHEMA_VERSION)?.trim()?.toIntOrNull()
            ?: return "バックアップの形式が正しくありません($KEY_SCHEMA_VERSION を読めません)。" +
                "このアプリで書き出した zip を選び直してください。"
        return when {
            version < 1 -> "バックアップの形式が正しくありません(データの版 $version)。取り込みを中止しました。"
            version <= supportedSchemaVersion -> null
            else -> "このバックアップは新しい版のアプリ(データの版 $version)で作られています。" +
                "このアプリ(版 $supportedSchemaVersion)では読めないため、取り込みを中止しました。" +
                "アプリを更新してから、もう一度お試しください。"
        }
    }

    fun manifestValue(manifestText: String?, key: String): String? =
        manifestText?.let { readProperties(it).getProperty(key) }

    // ---- entries.csv ----

    fun entriesCsv(entries: List<JournalEntry>): String = buildString {
        append(Csv.row(ENTRY_HEADER))
        entries.forEach { e ->
            append(
                Csv.row(
                    listOf(
                        e.id.toString(),
                        e.date.toString(),
                        e.title,
                        e.body,
                        e.moodLevel?.toString(),
                        ListCodec.encodeIds(e.tagIds),
                        ListCodec.encodeNames(e.photos),
                        e.promptUsedId?.toString(),
                        e.createdAt.toString(),
                        e.updatedAt.toString(),
                    ),
                ),
            )
        }
    }

    /** 読めない行(ID や日付が無い)は落とす。同じ ID が 2 回出たら先の行を残す。 */
    fun parseEntriesCsv(text: String): List<JournalEntry> =
        parseKeyed(text, ENTRY_HEADER) { get ->
            val id = get("id").toLongOrNull()?.takeIf { it > 0 } ?: return@parseKeyed null
            val date = runCatching { LocalDate.parse(get("date")) }.getOrNull() ?: return@parseKeyed null
            val createdAt = runCatching { Instant.parse(get("createdAt")) }.getOrNull() ?: Instant.EPOCH
            JournalEntry(
                id = id,
                date = date,
                title = EntryRules.normalizeTitle(get("title")),
                body = get("body"),
                moodLevel = Mood.valid(get("moodLevel").toIntOrNull()),
                tagIds = ListCodec.decodeIds(get("tagIds")),
                photos = ListCodec.decodeNames(get("photos")),
                promptUsedId = get("promptUsedId").toLongOrNull(),
                createdAt = createdAt,
                updatedAt = runCatching { Instant.parse(get("updatedAt")) }.getOrNull() ?: createdAt,
            )
        }.distinctBy { it.id }

    // ---- tags.csv ----

    fun tagsCsv(tags: List<Tag>): String = buildString {
        append(Csv.row(TAG_HEADER))
        tags.forEach { t -> append(Csv.row(listOf(t.id.toString(), t.name, t.colorArgb.toString()))) }
    }

    fun parseTagsCsv(text: String): List<Tag> =
        parseKeyed(text, TAG_HEADER) { get ->
            val id = get("id").toLongOrNull()?.takeIf { it > 0 } ?: return@parseKeyed null
            val name = Tags.normalizeName(get("name")).ifEmpty { return@parseKeyed null }
            Tag(id, name, get("colorArgb").toIntOrNull() ?: Tags.palette.first())
        }.distinctBy { it.id }

    // ---- settings.properties ----

    /**
     * 最後に自動バックアップした日時、アプリロック、保存先のフォルダは入れない。
     * どれも「この端末の状態」で、別の端末へ持っていくと食い違う(ロックが黙って外れる等)。
     */
    fun settingsProperties(s: AppSettings): String = writeProperties(
        Properties().apply {
            setProperty("writingReminderEnabled", s.writingReminderEnabled.toString())
            s.writingReminderTime?.let { setProperty("writingReminderTime", it) }
            setProperty("fontSize", s.fontSize.name)
            setProperty("lineSpacing", s.lineSpacing.name)
            setProperty("themeColorMode", s.themeColorMode.name)
            s.manualThemeColor?.let { setProperty("manualThemeColor", it.toString()) }
            setProperty("darkMode", s.darkMode.name)
            setProperty("autoBackupEnabled", s.autoBackupEnabled.toString())
            setProperty("autoBackupIntervalDays", s.autoBackupIntervalDays.toString())
            setProperty("autoBackupKeepCount", s.autoBackupKeepCount.toString())
            setProperty("promptEnabled", s.promptEnabled.toString())
        },
        "DuskPage settings",
    )

    /** 無いキーや読めない値は [base] の値のままにする(後からキーが増えても取り込みが失敗しないように)。 */
    fun parseSettings(text: String?, base: AppSettings = AppSettings()): AppSettings {
        val p = readProperties(text ?: return base)
        fun str(key: String): String? = p.getProperty(key)?.trim()?.ifBlank { null }
        fun int(key: String, fallback: Int, range: IntRange): Int =
            str(key)?.toIntOrNull()?.takeIf { it in range } ?: fallback
        fun bool(key: String, fallback: Boolean): Boolean = str(key)?.toBooleanStrictOrNull() ?: fallback
        fun <E : Enum<E>> choice(key: String, fallback: E, values: List<E>): E =
            values.firstOrNull { it.name == str(key) } ?: fallback

        return base.copy(
            writingReminderEnabled = bool("writingReminderEnabled", base.writingReminderEnabled),
            writingReminderTime = str("writingReminderTime")?.takeIf { ReminderRule.parseTime(it) != null }
                ?: base.writingReminderTime,
            fontSize = choice("fontSize", base.fontSize, FontSize.entries),
            lineSpacing = choice("lineSpacing", base.lineSpacing, LineSpacing.entries),
            themeColorMode = choice("themeColorMode", base.themeColorMode, ThemeColorMode.entries),
            manualThemeColor = str("manualThemeColor")?.toIntOrNull() ?: base.manualThemeColor,
            darkMode = choice("darkMode", base.darkMode, DarkMode.entries),
            autoBackupEnabled = bool("autoBackupEnabled", base.autoBackupEnabled),
            autoBackupIntervalDays = int("autoBackupIntervalDays", base.autoBackupIntervalDays, 1..365),
            autoBackupKeepCount = int("autoBackupKeepCount", base.autoBackupKeepCount, 1..99),
            promptEnabled = bool("promptEnabled", base.promptEnabled),
        )
    }

    // ---- 全体の検証 ----

    /**
     * zip から取り出したテキスト([TEXT_ENTRIES] の名前 → 中身)を検証して組み立てる。
     * [currentSettings] は、バックアップに入れていない設定(この端末の状態)を引き継ぐための今の設定。
     */
    fun parse(
        texts: Map<String, String>,
        supportedSchemaVersion: Int,
        currentSettings: AppSettings = AppSettings(),
    ): BackupParse {
        val manifest = texts[ENTRY_MANIFEST]
        validateManifest(manifest, supportedSchemaVersion)?.let { return BackupParse.Incompatible(it) }
        val entriesText = texts[ENTRY_ENTRIES]
            ?: return BackupParse.Incompatible("バックアップに $ENTRY_ENTRIES が入っていません。取り込みを中止しました。")

        val tags = parseTagsCsv(texts[ENTRY_TAGS].orEmpty())
        val tagIds = tags.map { it.id }.toSet()
        // 無いタグを指す ID は捨てる(残すと、後で同じ ID のタグを作ったときに勝手に付く)。
        val entries = parseEntriesCsv(entriesText).map { e -> e.copy(tagIds = e.tagIds.filter { it in tagIds }) }

        val declared = manifestValue(manifest, KEY_ENTRY_COUNT)?.trim()?.toIntOrNull()
        // 書き出したときは記録があったのに 1 件も読めないのは、中身が壊れている。
        // 通すと「0 件で置き換え」になり、確認を押しただけで日記が全部消える。
        if (declared != null && declared > 0 && entries.isEmpty()) {
            return BackupParse.Incompatible(
                "バックアップの記録を 1 件も読めませんでした(書き出したときは $declared 件)。" +
                    "いまの記録を守るため、取り込みを中止しました。",
            )
        }

        val warnings = buildList {
            if (declared != null && declared != entries.size) {
                add("記録の件数が合いません(書き出したときは $declared 件、読めたのは ${entries.size} 件)。読めなかった記録は取り込まれません。")
            }
        }
        return BackupParse.Ok(
            BackupContent(
                entries = entries,
                tags = tags,
                settings = parseSettings(texts[ENTRY_SETTINGS], currentSettings),
                exportedAt = manifestValue(manifest, KEY_EXPORTED_AT)?.let { runCatching { Instant.parse(it.trim()) }.getOrNull() },
                appVersionName = manifestValue(manifest, KEY_APP_VERSION),
                warnings = warnings,
            ),
        )
    }

    /**
     * zip の中の名前が `photos/<安全な名前>` ならその名前を返す。それ以外は null。
     * zip は外から来るファイルなので、`photos/../x` のような名前をそのまま使わない。
     */
    fun photoEntryName(entry: String?): String? {
        val raw = entry ?: return null
        if (!raw.startsWith(ENTRY_PHOTOS_DIR)) return null
        return raw.removePrefix(ENTRY_PHOTOS_DIR).takeIf(ListCodec::isSafeFileName)
    }

    /**
     * 記録が指している写真のうち、[available](zip から取り出せた物と、いま端末にある物)に無い物があれば、
     * 取り込む前に見せる注意を返す。書き出しは写真 1 枚の失敗で止めないので、欠けた zip があり得る。
     */
    fun missingPhotosWarning(entries: List<JournalEntry>, available: Set<String>): String? {
        val missing = entries.flatMap { it.photos }.toSet() - available
        return if (missing.isEmpty()) {
            null
        } else {
            "写真 ${missing.size} 枚が見つかりません(バックアップに入っていないか、読めませんでした)。その写真は表示できなくなります。"
        }
    }

    /** 書き出しの画面に出す、パスワードについての注意。十分なら null。 */
    fun passwordAdvice(password: String): String? = when {
        password.isEmpty() ->
            "パスワードなしで書き出すと、この zip を開ける人は誰でも日記を読めます。パスワードの設定を強くおすすめします。"
        password.length < MIN_PASSWORD ->
            "短いパスワードは破られやすくなります。$MIN_PASSWORD 文字以上をおすすめします。"
        else -> null
    }

    // ---- 共通 ----

    /** 見出しの名前で列を引く。変換が null を返した行は飛ばす。 */
    private fun <T> parseKeyed(
        text: String,
        expectedHeader: List<String>,
        transform: (get: (String) -> String) -> T?,
    ): List<T> {
        val rows = Csv.parseRows(text).filter { r -> r.any { it.isNotBlank() } }
        val header = rows.firstOrNull()?.map { it.trim() } ?: return emptyList()
        if (header.none { it in expectedHeader }) return emptyList()
        return rows.drop(1).mapNotNull { row ->
            transform { key -> header.indexOf(key).let { if (it < 0) "" else row.getOrNull(it).orEmpty() } }
        }
    }

    private fun writeProperties(props: Properties, comment: String): String =
        StringWriter().use { w ->
            props.store(w, comment)
            w.toString()
        }

    private fun readProperties(text: String): Properties =
        Properties().apply { StringReader(text).use { load(it) } }
}
