package com.quran.chroma

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.effect.ScaleAndRotateTransformation

@UnstableApi
object ChromaCompositor {
    fun create(base: Uri, chroma: Uri, settings: ChromaSettings): Composition {
        val background = EditedMediaItem.Builder(MediaItem.fromUri(base)).build()
        val foreground = EditedMediaItem.Builder(MediaItem.fromUri(chroma))
            .setRemoveAudio(true)
            .setEffects(Effects(emptyList(), listOf(
                ChromaKeyEffect(settings.threshold, settings.softness),
                ScaleAndRotateTransformation.Builder()
                    .setScale(settings.scale, settings.scale).build()
            )))
            .build()
        return Composition.Builder(listOf(
            EditedMediaItemSequence(listOf(background)),
            EditedMediaItemSequence(listOf(foreground))
        )).build()
    }
}
