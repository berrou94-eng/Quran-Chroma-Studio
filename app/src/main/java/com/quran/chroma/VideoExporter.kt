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
    fun export(composition: Composition, finished: (String) -> Unit, failed: (String) -> Unit) {
        val file = File(context.cacheDir, "quran_" + System.currentTimeMillis() + ".mp4")
        transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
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
                file.delete()
                failed(exportException.message ?: "Export failed")
            }
        }).build()
        try { transformer?.start(composition, file.absolutePath) } catch (e: Exception) { failed(e.message ?: "Export failed") }
    }
    fun cancel() { transformer?.cancel() }
}
