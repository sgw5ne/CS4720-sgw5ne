package edu.virginia.cs4720.sgw5ne.finalproject.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Why a picked file couldn't be used. */
class MediaTooLargeException : Exception()
class UnsupportedMediaException : Exception()

/** A photo ready to save: the full picture and a small preview of it, both JPEG. */
class PreparedPhoto(val full: ByteArray, val thumb: ByteArray)

/**
 * Photos kept in Firestore itself (Firebase Storage needs a paid plan). A Firestore document holds
 * at most 1 MiB, so photos are shrunk and compressed to fit:
 *  - a small preview ([THUMB_SIDE] px) goes in the listing (an event's media, a chat message), so
 *    grids and chats load quickly;
 *  - the full photo ([FULL_SIDE] px, under [FULL_MAX_BYTES]) goes in its own document, in a field
 *    named [BYTES], loaded only when someone opens it.
 */
object PhotoStore {
    const val BYTES = "bytes"
    const val FULL_SIDE = 1600
    /** Keep in step with firestore.rules. */
    const val FULL_MAX_BYTES = 900_000
    const val THUMB_SIDE = 360
    const val THUMB_MAX_BYTES = 48_000
    const val AVATAR_SIDE = 256
    const val AVATAR_MAX_BYTES = 64_000

    /** Full photos already loaded, by document path (about 24 MB of them). */
    private val cache = object : LruCache<String, ByteArray>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    /** The photo at [uri] as a full picture and a preview. */
    suspend fun prepare(resolver: ContentResolver, uri: Uri): PreparedPhoto = withContext(Dispatchers.Default) {
        val bitmap = decode(resolver, uri, FULL_SIDE)
        PreparedPhoto(full = encode(bitmap, FULL_MAX_BYTES), thumb = encode(scaled(bitmap, THUMB_SIDE), THUMB_MAX_BYTES))
    }

    /** The photo at [uri] at most [side] px and [maxBytes] (e.g. a profile picture). */
    suspend fun jpeg(resolver: ContentResolver, uri: Uri, side: Int, maxBytes: Int): ByteArray =
        withContext(Dispatchers.Default) { encode(decode(resolver, uri, side), maxBytes) }

    /** The photo saved at document [path] (in its [BYTES] field), or null if it's gone. */
    suspend fun load(db: FirebaseFirestore, path: String): ByteArray? {
        cache.get(path)?.let { return it }
        val bytes = db.document(path).get().await().getBlob(BYTES)?.toBytes() ?: return null
        cache.put(path, bytes)
        return bytes
    }

    fun blob(bytes: ByteArray): Blob = Blob.fromBytes(bytes)

    private fun decode(resolver: ContentResolver, uri: Uri, maxSide: Int): Bitmap {
        val type = resolver.getType(uri)
        if (type != null && !type.startsWith("image/")) throw UnsupportedMediaException()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // ImageDecoder also turns the photo upright from its camera orientation.
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    val longer = maxOf(info.size.width, info.size.height)
                    if (longer > maxSide) {
                        val scale = maxSide.toFloat() / longer
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                // Read the size first, then decode at roughly the size needed.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                scaled(bitmap ?: error("Not an image"), maxSide)
            }
        }.getOrElse { throw UnsupportedMediaException() }
    }

    private fun scaled(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longer = maxOf(bitmap.width, bitmap.height)
        if (longer <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longer
        return Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true
        )
    }

    /** JPEG under [maxBytes]: lowers the quality first, then the size, until it fits. */
    private fun encode(bitmap: Bitmap, maxBytes: Int): ByteArray {
        var current = bitmap
        repeat(4) {
            for (quality in intArrayOf(85, 70, 55, 40)) {
                val bytes = ByteArrayOutputStream().use { out ->
                    current.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    out.toByteArray()
                }
                if (bytes.size <= maxBytes) return bytes
            }
            current = scaled(current, (maxOf(current.width, current.height) * 0.75f).toInt())
        }
        throw MediaTooLargeException()
    }
}
