package com.quran.chroma

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.effect.OverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects

@UnstableApi
object ChromaCompositor {
    fun create(context: android.content.Context, base: Uri, chroma: Uri?, settings: ChromaSettings, verses: List<VerseClip>): Composition {
        val background = EditedMediaItem.Builder(MediaItem.fromUri(base)).build()
        val effects = if (verses.isEmpty()) Effects.EMPTY else Effects(emptyList(),
            listOf(androidx.media3.effect.OverlayEffect(listOf(VerseOverlay(context, verses)))))
        if (chroma == null) return Composition.Builder(EditedMediaItemSequence(listOf(background)))
            .setEffects(effects).build()
        val clip = MediaItem.Builder().setUri(chroma).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs((-settings.offsetMs).coerceAtLeast(0L)).build()
        ).build()
        val foreground = EditedMediaItem.Builder(clip)
            .setRemoveAudio(true)
            .setEffects(Effects(emptyList(), listOf(ChromaKeyEffect(settings.threshold, settings.softness, settings.keyColor, settings.opacity))))
            .build()
        return Composition.Builder(listOf(
            EditedMediaItemSequence(listOf(foreground)),
            EditedMediaItemSequence(listOf(background))
        )).setEffects(effects).setVideoCompositorSettings(object : VideoCompositorSettings {
            override fun getOutputSize(inputSizes: List<Size>): Size = inputSizes.last()
            override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                val builder = OverlaySettings.Builder()
                if (inputId == 0) {
                    builder.setScale(settings.scale, settings.scale)
                    if (presentationTimeUs < settings.offsetMs.coerceAtLeast(0L) * 1000L) builder.setAlphaScale(0f)
                    builder.setBackgroundFrameAnchor(settings.x, settings.y)
                }
                return builder.build()
            }
        }).build()
    }
}
