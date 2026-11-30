package com.berrou94.quranchromastudio

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import com.quran.chroma.ChromaCompositor
import com.quran.chroma.ChromaSettings
import com.quran.chroma.VerseClip
import com.quran.chroma.VideoExporter
import java.io.File

@UnstableApi
class ExportEngine(private val app: Context) : VideoExporter(app) {
    fun exportVideoWithVerses(videoUri: String, verseImagePath: String, verseStartMs: Long,
        verseEndMs: Long, outputPath: String, onProgress: (Float) -> Unit,
        onComplete: () -> Unit, onError: (Exception) -> Unit) {
        fun uri(input: String) = Uri.parse(input).let { if (it.scheme == null) Uri.fromFile(File(input)) else it }
        try {
            require(verseStartMs >= 0 && verseEndMs > verseStartMs) { "Invalid verse interval" }
            val composition = ChromaCompositor.create(app, uri(videoUri), null, ChromaSettings(),
                listOf(VerseClip(uri(verseImagePath), verseStartMs, verseEndMs)))
            export(composition, { onComplete() }, { onError(IllegalStateException(it)) },
                progress = { onProgress(it / 100f) }, destination = File(outputPath))
        } catch (e: Exception) { onError(e) }
    }
}
