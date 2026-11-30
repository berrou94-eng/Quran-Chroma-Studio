package com.quran.chroma

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings

@UnstableApi
class VerseOverlay(private val context: Context, clips: List<VerseClip>) : BitmapOverlay() {
    private val ordered = clips.sortedBy { it.startMs }
    private val blank = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private var image = blank
    private var current: Uri? = null
    private var frame = Size(1920, 1080)

    override fun configure(videoSize: Size) { frame = videoSize }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1000
        val uri = ordered.lastOrNull { ms >= it.startMs && ms < it.endMs }?.uri
        if (uri == current) return image
        image = if (uri == null) blank else try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            fun decode() = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
            decode()
            require(options.outWidth > 0 && options.outHeight > 0)
            options.inJustDecodeBounds = false
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize >
                maxOf(frame.width, frame.height) * 2) options.inSampleSize *= 2
            requireNotNull(decode())
        } catch (e: Exception) { throw VideoFrameProcessingException(e) }
        current = uri
        return image
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val bitmap = getBitmap(presentationTimeUs)
        val fit = minOf(frame.width.toFloat() / bitmap.width, frame.height.toFloat() / bitmap.height)
        val ms = presentationTimeUs / 1000
        val clip = ordered.lastOrNull { ms >= it.startMs && ms < it.endMs }
        val scale = fit * (clip?.scale ?: 1f)
        return OverlaySettings.Builder().setScale(scale,scale).setBackgroundFrameAnchor(clip?.x ?: 0f, clip?.y ?: 0f).build()
    }
}
