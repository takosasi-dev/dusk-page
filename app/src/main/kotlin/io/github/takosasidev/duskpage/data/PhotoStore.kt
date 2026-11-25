package io.github.takosasidev.duskpage.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 記録に添える写真の置き場。実体は filesDir/photos/ に置き、DB にはファイル名だけを持つ。
 * 取り込むときに必ず縮める(縮めないと、バックアップの zip が使えない大きさになる)。
 * 元の写真には触らない。選んだ写真を端末から消しても、取り込んだ分は残る。
 */
object PhotoStore {
    private const val MAX_EDGE = 1600
    private const val JPEG_QUALITY = 85
    private const val DIR_NAME = "photos"
    private const val CAMERA_DIR = "camera"

    fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /**
     * カメラに撮った写真を書いてもらう一時ファイルの URI。CAMERA の権限は要らない
     * (撮るのはカメラのアプリで、こちらは書き先を渡すだけ)。
     */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }
        val file = File(dir, "capture.jpg").apply { delete() }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun clearCameraTemp(context: Context) {
        runCatching { File(context.cacheDir, CAMERA_DIR).deleteRecursively() }
    }

    /** 取り込めたらファイル名、だめなら null。写真 1 枚のために記録の保存を止めない。 */
    suspend fun save(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaled(context, uri) ?: return@runCatching null
            val rotated = applyExifRotation(context, uri, bitmap)
            val name = "${UUID.randomUUID()}.jpg"
            file(context, name).outputStream().use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            if (rotated !== bitmap) bitmap.recycle()
            rotated.recycle()
            name
        }.getOrNull()
    }

    suspend fun delete(context: Context, names: Collection<String>) = withContext(Dispatchers.IO) {
        names.forEach { runCatching { file(context, it).delete() } }
        PhotoLoader.evict(names)
    }

    /** どの記録からも指されていない写真を消す(編集で外した分、取り込みで入れ替わった分)。 */
    suspend fun pruneOrphans(context: Context, referenced: Set<String>) = withContext(Dispatchers.IO) {
        runCatching {
            dir(context).listFiles()?.forEach { f -> if (f.name !in referenced) f.delete() }
        }
        Unit
    }

    /** 大きい画像をそのまま読むとメモリが足りなくなるので、読む段階で間引く。 */
    private fun decodeScaled(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_EDGE || bounds.outHeight / (sample * 2) >= MAX_EDGE) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= MAX_EDGE) return decoded
        val scale = MAX_EDGE.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /** カメラは画素を回さず向きだけを Exif に書くので、こちらで回して保存する。 */
    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }
}

/** 保存した写真を、表示する大きさまで間引いて読む。小さい物だけを使い回す。 */
object PhotoLoader {
    private const val CACHEABLE_MAX_PX = 256
    private const val CACHE_BYTES = 4 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun cached(name: String, reqPx: Int): Bitmap? = if (reqPx <= CACHEABLE_MAX_PX) cache.get(name) else null

    /** ファイルが消えている・壊れているときは null(呼ぶ側が代わりの絵を出す)。例外で画面を落とさない。 */
    suspend fun decodeSampled(context: Context, name: String, reqPx: Int): Bitmap? {
        cached(name, reqPx)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val f = PhotoStore.file(context, name)
                if (!f.exists()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= reqPx) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()?.also { bmp -> if (reqPx <= CACHEABLE_MAX_PX) cache.put(name, bmp) }
        }
    }

    fun evict(names: Collection<String>) = names.forEach { cache.remove(it) }
}
