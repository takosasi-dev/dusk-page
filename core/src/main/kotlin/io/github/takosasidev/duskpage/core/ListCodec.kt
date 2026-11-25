package io.github.takosasidev.duskpage.core

/**
 * DB とバックアップの 1 つの列に、ID や写真の名前の並びを入れるための変換。
 * 形は JSON の配列(`[1,2]`、`["a.jpg"]`)。JSON の部品を足さずに済むよう、入る値を絞っている。
 */
object ListCodec {

    private val safeName = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
    private val quoted = Regex("\"([^\"]*)\"")

    /**
     * 写真の名前として安全か。フォルダの区切りや `..` を含む名前を通すと、
     * 外から来た zip にアプリのフォルダの外へ書かされる。
     */
    fun isSafeFileName(name: String): Boolean = safeName.matches(name)

    fun encodeIds(ids: List<Long>): String = ids.joinToString(",", "[", "]")

    fun decodeIds(text: String?): List<Long> =
        text.orEmpty().trim().removePrefix("[").removeSuffix("]")
            .split(',').mapNotNull { it.trim().toLongOrNull() }.distinct()

    fun encodeNames(names: List<String>): String =
        names.filter(::isSafeFileName).joinToString(",", "[", "]") { "\"$it\"" }

    fun decodeNames(text: String?): List<String> =
        quoted.findAll(text.orEmpty()).map { it.groupValues[1] }.filter(::isSafeFileName).distinct().toList()
}
