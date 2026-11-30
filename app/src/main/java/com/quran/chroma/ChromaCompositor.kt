package com.quran.chroma

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.*
import androidx.media3.transformer.*
import java.io.File

@UnstableApi
object ChromaCompositor {
    private fun duration(context: Context, uri: Uri): Long {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(context, uri)
            return requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()) {
                "تعذرت قراءة مدة الفيديو"
            }
        } finally { reader.release() }
    }

    private fun clip(uri: Uri, from: Long, to: Long): MediaItem = MediaItem.Builder().setUri(uri)
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(from).setEndPositionMs(to).build()).build()

    private fun padding(context: Context, ms: Long, fps: Int): EditedMediaItem {
        val file = File(context.cacheDir,"chroma-padding.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
        return EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(file)).setImageDurationMs(ms).build())
            .setFrameRate(fps.takeIf { it > 0 } ?: 30).build()
    }

    fun create(context: Context, base: Uri, chroma: Uri?, settings: ChromaSettings,
        verses: List<VerseClip>, options: OutputSettings = OutputSettings(), recitation: Uri? = null): Composition {
        val baseDuration = duration(context,base)
        val start = options.fromMs
        val end = if (options.toMs == 0L) baseDuration else minOf(baseDuration,options.toMs)
        require(start in 0 until end) { "توقيت القص خارج مدة الفيديو" }
        val mixer = ChannelMixingAudioProcessor()
        if (options.volume != 100) for (channels in 1..8)
            mixer.putChannelMixingMatrix(ChannelMixingMatrix.create(channels, channels).scaleBy(options.volume/100f))
        val audioEffects = Effects(if (options.volume==100) emptyList() else listOf(mixer),emptyList())
        val background = EditedMediaItem.Builder(if(start==0L && end==baseDuration) MediaItem.fromUri(base) else clip(base,start,end))
            .setRemoveAudio(recitation != null).setEffects(if (recitation == null) audioEffects else Effects.EMPTY).build()
        val effects = mutableListOf<Effect>()
        if(options.height>0) effects.add(Presentation.createForHeight(options.height))
        if(options.fps>0) effects.add(FrameDropEffect.createDefaultFrameDropEffect(options.fps.toFloat()))
        val visible = verses.filter { it.startMs<end && it.endMs>start }.map {
            it.copy(startMs=(it.startMs-start).coerceAtLeast(0),endMs=it.endMs-start)
        }
        if (visible.isNotEmpty()) effects.add(OverlayEffect(listOf(VerseOverlay(context,visible))))
        val baseSequence = EditedMediaItemSequence(listOf(background))
        val outputEffects = Effects(emptyList(),effects)
        val sequences = mutableListOf(baseSequence)
        if (recitation != null) {
            val audioEnd = minOf(end,duration(context,recitation))
            require(audioEnd>start) { "ملف التلاوة أقصر من بداية القص" }
            val track=EditedMediaItem.Builder(clip(recitation,start,audioEnd)).setRemoveVideo(true).setEffects(audioEffects).build()
            sequences.add(EditedMediaItemSequence(listOf(track)))
        }
        fun baseOnly() = Composition.Builder(sequences).setEffects(outputEffects).build()
        if (chroma == null) return baseOnly()
        val chromaDuration = duration(context,chroma)
        val visibleStart = maxOf(start,settings.offsetMs)
        val visibleEnd = minOf(end,settings.offsetMs+chromaDuration)
        if(visibleStart>=visibleEnd) return baseOnly()
        val key = ChromaKeyEffect(settings.threshold,settings.softness,settings.keyColor,settings.opacity)
        val layer = EditedMediaItem.Builder(clip(chroma,visibleStart-settings.offsetMs,visibleEnd-settings.offsetMs))
            .setRemoveAudio(true).setEffects(Effects(emptyList(),listOf(key))).build()
        val items = mutableListOf<EditedMediaItem>()
        if (visibleStart>start) items.add(padding(context,visibleStart-start,options.fps))
        items.add(layer)
        if (visibleEnd<end) items.add(padding(context,end-visibleEnd,options.fps))
        sequences.add(0,EditedMediaItemSequence(items))
        return Composition.Builder(sequences).setEffects(outputEffects)
            .setVideoCompositorSettings(object : VideoCompositorSettings {
                override fun getOutputSize(inputSizes: List<Size>) = inputSizes[1]
                override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                    val builder=OverlaySettings.Builder()
                    if(inputId==0) {
                        builder.setScale(settings.scale,settings.scale).setBackgroundFrameAnchor(settings.x,settings.y)
                        val time=start+presentationTimeUs/1000
                        if(time<visibleStart || time>=visibleEnd) builder.setAlphaScale(0f)
                    }
                    return builder.build()
                }
            }).build()
    }
}
