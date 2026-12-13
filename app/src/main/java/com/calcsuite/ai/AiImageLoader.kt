// The platform's own picture reader is used rather than the androidx one,
// because it reads the orientation from API 24, which is below the app's
// own minimum, and it saves a dependency.
@file:Suppress("ExifInterface")

package com.calcsuite.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.core.graphics.scale
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads a picture that the user chose or took.
 *
 * The picture is turned the way the camera held it, so a photograph taken
 * sideways is sent the right way up, and it is made smaller when it is very
 * large, because the providers resize it anyway and a smaller picture is
 * quicker to send.
 */
object AiImageLoader {

    /** The longest side that is sent, in pixels. */
    const val MAX_SIDE = 1600

    /** The pictures that are too large to send. */
    const val MAX_BYTES = 8 * 1024 * 1024

    /** The quality the picture is saved at. */
    private const val QUALITY = 90

    /** The result of reading a picture. */
    sealed interface Result {
        /** The picture was read and is ready to send. */
        data class Ready(val image: AiImage) : Result

        /** The picture could not be read. */
        data class Failed(val message: String) : Result
    }

    /**
     * Reads at most [limit] bytes from a stream, stopping as soon as one more
     * byte appears. The caller's stream is closed. This is kept at file level
     * so the byte cap can be tested without an Android picture.
     */
    internal fun readCapped(stream: InputStream, limit: Int): CappedRead = try {
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val room = limit + 1 - total
                if (room <= 0) return CappedRead.TooLarge
                val read = input.read(chunk, 0, minOf(chunk.size, room))
                if (read <= 0) break
                out.write(chunk, 0, read)
                total += read
            }
            if (total > limit) CappedRead.TooLarge else CappedRead.Bytes(out.toByteArray())
        }
    } catch (e: Exception) {
        CappedRead.Failed
    }

    /** One bounded read of a picture, before any decoding happens. */
    internal sealed interface CappedRead {
        data class Bytes(val bytes: ByteArray) : CappedRead
        data object TooLarge : CappedRead
        data object Failed : CappedRead
    }

    /**
     * Reads the picture at the address.
     *
     * The bytes are read first, under a strict byte cap, and the type is taken
     * from them, so a picture with the wrong name is still read as what it is.
     * The cap is applied while reading: an oversized file is never held in
     * memory in full.
     */
    fun load(context: Context, uri: Uri): Result {
        val read = try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return Result.Failed("That picture could not be opened.")
            readCapped(stream, MAX_BYTES)
        } catch (e: Exception) {
            CappedRead.Failed
        }
        val raw = when (read) {
            CappedRead.Failed -> return Result.Failed("That picture could not be opened.")
            CappedRead.TooLarge -> return Result.Failed("That picture is too large to send.")
            is CappedRead.Bytes -> read.bytes
        }

        // 25-F19: HEIC/AVIF/GIF/BMP pictures are not refused up front. The
        // bytes are decoded below (BitmapFactory reads them where the
        // platform supports the format) and always re-encoded as JPEG, so
        // no provider is ever sent the original format, and a format the
        // device cannot decode fails as a decode failure instead.
        // The orientation is read from the bytes already in memory, so the
        // file is not opened a second time and the same cap applies here too.
        val transform = readOrientationTransform(raw)
        val scaled = resize(raw, transform)

        // 25-F32 (Low): a picture still over the byte cap after resizing is
        // too large, not undecodable; the two failures now say so apart.
        return when (scaled) {
            is ResizeOutcome.Ready -> Result.Ready(scaled.image)
            ResizeOutcome.TooLarge ->
                Result.Failed("That picture is too large to send even after resizing.")
            ResizeOutcome.Undecodable -> Result.Failed("That picture could not be decoded.")
        }
    }

    /**
     * The turn a picture needs, as (clockwise degrees, flip horizontally
     * first). Every EXIF orientation is one of these two operations: a
     * vertical flip is a horizontal flip followed by 180 degrees, TRANSPOSE
     * is a horizontal flip followed by 270 degrees, and TRANSVERSE a
     * horizontal flip followed by 90 degrees. 25-F20: the mirrored
     * orientations (front-camera pictures) were previously dropped.
     *
     * Kept free of Android types so the mapping can be unit-tested.
     */
    internal fun orientationTransform(orientation: Int): Pair<Float, Boolean> =
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> 0f to true
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f to false
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f to true
            ExifInterface.ORIENTATION_TRANSPOSE -> 270f to true
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f to false
            ExifInterface.ORIENTATION_TRANSVERSE -> 90f to true
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f to false
            else -> 0f to false
        }

    /**
     * The way the picture has to be turned.
     *
     * The camera records it, so the picture is read back the right way up.
     */
    private fun readOrientationTransform(raw: ByteArray): Pair<Float, Boolean> = try {
        orientationTransform(
            ExifInterface(ByteArrayInputStream(raw)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            ),
        )
    } catch (e: Exception) {
        0f to false
    }

    /**
     * Turns the picture and makes it smaller when it is large.
     *
     * The picture is saved as a JPEG, which every provider reads, and the
     * quality is kept high so that small symbols and handwriting survive.
     */
    /** Why a resize can end without an image (25-F32). */
    private sealed interface ResizeOutcome {
        data class Ready(val image: AiImage) : ResizeOutcome
        data object Undecodable : ResizeOutcome
        data object TooLarge : ResizeOutcome
    }

    private fun resize(raw: ByteArray, transform: Pair<Float, Boolean>): ResizeOutcome {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ResizeOutcome.Undecodable

        val (degrees, flipHorizontal) = transform
        // The picture is first made small enough to decode, and then to the
        // size that is sent. A turned picture costs a second full-size
        // bitmap copy, so it is sampled one step smaller (25-F32).
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, degrees != 0f || flipHorizontal)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
            ?: return ResizeOutcome.Undecodable
        val turned = if (degrees == 0f && !flipHorizontal) {
            decoded
        } else {
            // Flip first, then turn: postScale followed by postRotate applies
            // the rotation after the mirror (25-F20).
            val matrix = Matrix().apply {
                if (flipHorizontal) postScale(-1f, 1f)
                if (degrees != 0f) postRotate(degrees)
            }
            val turned = Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                matrix,
                true,
            )
            if (turned != decoded) decoded.recycle()
            turned
        }

        val longest = maxOf(turned.width, turned.height)
        val final = if (longest > MAX_SIDE) {
            val factor = MAX_SIDE.toDouble() / longest
            val smaller = turned.scale(
                (turned.width * factor).toInt().coerceAtLeast(1),
                (turned.height * factor).toInt().coerceAtLeast(1),
            )
            if (smaller != turned) turned.recycle()
            smaller
        } else {
            turned
        }

        val out = ByteArrayOutputStream()
        final.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        if (out.size() > MAX_BYTES) {
            final.recycle()
            return ResizeOutcome.TooLarge
        }
        val bytes = out.toByteArray()
        final.recycle()
        if (bytes.isEmpty()) return ResizeOutcome.Undecodable
        return ResizeOutcome.Ready(AiImage(bytes, AiImage.JPEG))
    }

    /**
     * How much the picture is made smaller before it is decoded. The loop
     * leaves the decoded long side below 2*MAX_SIDE; a picture that still
     * has to be turned gets one extra halving (25-F32), because the turn
     * copies the whole decoded bitmap — decoding a 3200px square picture
     * and rotating it held ~80MB at once on low-RAM phones.
     */
    internal fun sampleSize(width: Int, height: Int, needsTurn: Boolean = false): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= MAX_SIDE) {
            longest /= 2
            sample *= 2
        }
        if (needsTurn) sample *= 2
        return sample
    }
}
