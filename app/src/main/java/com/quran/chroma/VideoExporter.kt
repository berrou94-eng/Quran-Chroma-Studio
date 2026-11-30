package com.quran.chroma

import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.*
import java.io.File

@UnstableApi
open class VideoExporter(private val context: Context) {
    @Volatile private var cancelled = false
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
    fun export(composition: Composition, finished: (String) -> Unit, failed: (String) -> Unit, bitrate: Int = 8_000_000, progress: (Int) -> Unit = {}, previewOnly: Boolean = false, destination: File? = null) {
        cancelled = false
        val directory = destination?.absoluteFile?.parentFile ?: context.cacheDir
        require(directory.isDirectory || directory.mkdirs()) { "Cannot create output directory" }
        require(destination == null || !destination.exists()) { "Output already exists" }
        val file = File.createTempFile("quran_", ".mp4", directory)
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
                if (destination != null) {
                    outputFile = null
                    if (file.renameTo(destination)) { progressCallback(100); finished(destination.absolutePath) }
                    else { file.delete(); failed("Cannot save output") }
                    return
                }
                if (previewOnly) { outputFile = null; finished(android.net.Uri.fromFile(file).toString()); return }
                outputFile = null
                Thread {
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
                            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { input ->
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    if (cancelled) throw java.io.InterruptedIOException()
                                    val size = input.read(buffer); if (size < 0) break
                                    out.write(buffer, 0, size)
                                } } } ?: error("Cannot open output")
                            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
                        file.delete()
                        handler.post { if (!cancelled) { progressCallback(100); finished(uri.toString()) } }
                    } else {
                        val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: context.filesDir
                        val saved = File(dir,file.name)
                        file.copyTo(saved, overwrite = false)
                        val uri = androidx.core.content.FileProvider.getUriForFile(context,context.packageName+".exports",saved)
                        handler.post { if (!cancelled) { progressCallback(100); finished(uri.toString()) } }
                    }
                } catch (e: Exception) { handler.post { if (!cancelled) failed(e.message ?: "Save failed") } }
                finally { file.delete() }
                }.start()
            }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                stopTracking()
                file.delete()
                failed(exportException.message ?: "Export failed")
            }
        }).build()
        try { transformer?.start(composition, file.absolutePath); handler.post(updater) } catch (e: Exception) { stopTracking(); file.delete(); failed(e.message ?: "Export failed") }
    }
    fun cancel() { cancelled = true; transformer?.cancel(); stopTracking(); outputFile?.delete(); outputFile = null }
}
