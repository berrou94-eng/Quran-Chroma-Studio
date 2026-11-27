package com.quran.chroma

import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.*
import java.io.File

@UnstableApi
class VideoExporter(private val context: Context) {
    private var transformer: Transformer? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val progressHolder = ProgressHolder()
    private var outputFile: File? = null
    private var progressCallback: (Int) -> Unit = {}
    private val updater = object : Runnable {
        override fun run() {
            val t = transformer ?: return
            val state = t.getProgress(progressHolder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) progressCallback(progressHolder.progress)
            handler.postDelayed(this, 400)
        }
    }
    private fun stopTracking() {
        handler.removeCallbacks(updater)
        transformer = null
    }
    fun export(composition: Composition, finished: (String) -> Unit, failed: (String) -> Unit, bitrate: Int = 8_000_000, progress: (Int) -> Unit = {}) {
        val file = File(context.cacheDir, "quran_" + System.currentTimeMillis() + ".mp4")
        outputFile = file
        progressCallback = progress
        val encoder = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
            .setEnableFallback(true).build()
        transformer = Transformer.Builder(context)
            .setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
            .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoder).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                stopTracking()
                progressCallback(100)
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/QuranChroma")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                        val resolver = context.contentResolver
                        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Cannot create output")
                        try {
                            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Cannot open output")
                            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
                        file.delete()
                        finished(uri.toString())
                    } else {
                        finished(file.absolutePath)
                    }
                } catch (e: Exception) { failed(e.message ?: "Save failed") }
            }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                stopTracking()
                file.delete()
                failed(exportException.message ?: "Export failed")
            }
        }).build()
        try { transformer?.start(composition, file.absolutePath); handler.post(updater) } catch (e: Exception) { stopTracking(); file.delete(); failed(e.message ?: "Export failed") }
    }
    fun cancel() { transformer?.cancel(); stopTracking(); outputFile?.delete(); outputFile = null }
}
