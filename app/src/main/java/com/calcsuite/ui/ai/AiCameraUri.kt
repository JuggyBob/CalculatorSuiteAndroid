package com.calcsuite.ui.ai

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.calcsuite.ai.AiImage
import java.io.File

/**
 * Where the camera may write the photograph.
 *
 * The app has no camera of its own: it asks the phone's camera app to take
 * the picture and gives it somewhere to put it. The file is in the app's own
 * storage, and it is made by the app, so nothing is asked of the user and
 * no permission is needed.
 */
object AiCameraUri {

    /** The name of the file the picture is written to. */
    private const val FILE_NAME = "ai-problem.jpg"

    /** The place the photograph is written to. */
    private fun file(context: Context): File =
        File(context.cacheDir, "ai").apply {
            if (!exists()) mkdirs()
        }

    /**
     * A place for the camera to write to.
     *
     * The file is emptied first, because the camera app overwrites it
     * rather than adding to it.
     */
    fun create(context: Context): Uri {
        val target = file(context).let { directory ->
            File(directory, FILE_NAME).apply {
                if (exists()) delete()
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
    }

    /**
     * The photograph file, when the camera has written one there.
     *
     * Fallback for a pending camera URI lost when the process died while the
     * camera app was in front (25-F21): the file name never changes, so the
     * picture can still be found.
     */
    fun existing(context: Context): Uri? {
        val target = File(file(context), FILE_NAME)
        return if (target.exists() && target.length() > 0) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        } else {
            null
        }
    }
}

/**
 * Decodes a bounded preview of a picture.
 *
 * Camera JPEGs are several megapixels; decoding one at full resolution on the
 * composition thread janks the UI and leaves a large Bitmap in memory. Read the
 * bounds first and load only the power-of-two sample needed for [maxSide].
 * The caller must invoke this off the main thread (see PicturePreview).
 */
internal fun ByteArray.decodePreview(maxSide: Int = 1200): android.graphics.Bitmap? {
    return try {
        if (isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(this, 0, size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        var longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / 2 >= maxSide) {
            longest /= 2
            sample *= 2
        }
        BitmapFactory.decodeByteArray(
            this,
            0,
            size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    } catch (e: Exception) {
        null
    }
}
