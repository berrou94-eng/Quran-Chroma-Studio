package com.quran.chroma

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@UnstableApi
class ExportTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun png(name: String, color: Int): Uri {
        val file = File(context.cacheDir, name)
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    private fun export(composition: Composition): Uri {
        val done = CountDownLatch(1)
        var result: String? = null
        var failure: String? = null
        instrumentation.runOnMainSync {
            VideoExporter(context).export(composition, { result = it; done.countDown() },
                { failure = it; done.countDown() }, bitrate = 2000000)
        }
        assertTrue("Timed out encoding", done.await(75, TimeUnit.SECONDS))
        assertNull(failure)
        return Uri.parse(requireNotNull(result))
    }

    @Test fun timedImagesAndChromaSurviveExport() {
        val tone = File(context.cacheDir, "tone.wav")
        val samples = 48000 * 3
        val wav = java.nio.ByteBuffer.allocate(44 + samples * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()); wav.putInt(wav.capacity()-8); wav.put("WAVEfmt ".toByteArray())
        wav.putInt(16); wav.putShort(1); wav.putShort(1); wav.putInt(48000); wav.putInt(96000)
        wav.putShort(2); wav.putShort(16); wav.put("data".toByteArray()); wav.putInt(samples * 2)
        repeat(samples) { wav.putShort((5000 * kotlin.math.sin(2 * Math.PI * 440 * it / 48000)).toInt().toShort()) }
        tone.writeBytes(wav.array())
        fun still(uri: Uri) = EditedMediaItem.Builder(MediaItem.Builder().setUri(uri)
            .setImageDurationMs(3000).build()).setFrameRate(24).build()
        val audio = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(tone))).build()
        val base = export(Composition.Builder(listOf(EditedMediaItemSequence(listOf(still(png("base.png", Color.BLUE)))),
            EditedMediaItemSequence(listOf(audio)))).build())
        val green = export(Composition.Builder(EditedMediaItemSequence(listOf(still(png("green.png", Color.GREEN))))).build())
        val clips = listOf(VerseClip(png("one.png", Color.RED), 500, 1250),
            VerseClip(png("two.png", Color.WHITE), 1500, 2250))
        for (key in listOf(null, green)) {
            val result = export(ChromaCompositor.create(context, base, key, ChromaSettings(), clips))
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, result)
                assertEquals("yes", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertTrue("duration=$duration", duration in 2850..3150)
                for ((time, expected) in listOf(250 to Color.BLUE, 750 to Color.RED,
                    1375 to Color.BLUE, 1800 to Color.WHITE, 2500 to Color.BLUE)) {
                    val bmp = reader.getFrameAtTime(time*1000L, MediaMetadataRetriever.OPTION_CLOSEST)!!
                    val color = bmp.getPixel(bmp.width/2,bmp.height/2)
                    for (shift in listOf(0,8,16)) assertTrue("key=$key, time=$time, color=${Integer.toHexString(color)}",
                        kotlin.math.abs(((color shr shift) and 255)-((expected shr shift) and 255)) < 70)
                    bmp.recycle()
                }
            } finally { reader.release(); context.contentResolver.delete(result,null,null) }
        }
        val trimmed = export(ChromaCompositor.create(context,base,null,ChromaSettings(),clips,
            OutputSettings(height=480,fps=24,volume=75,fromMs=500,toMs=2500)))
        val trimmedReader = MediaMetadataRetriever()
        try {
            trimmedReader.setDataSource(context,trimmed)
            assertEquals("480",trimmedReader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
            val ms=trimmedReader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            assertTrue("trimmed duration=$ms",ms in 1900..2100)
            val frame=trimmedReader.getFrameAtTime(250000, MediaMetadataRetriever.OPTION_CLOSEST)!!
            assertTrue(Color.red(frame.getPixel(frame.width/2,frame.height/2))>190)
            frame.recycle()
        } finally { trimmedReader.release(); context.contentResolver.delete(trimmed,null,null) }
        val explicitFile=File(context.cacheDir,"timed-verse-output.mp4").apply { delete() }
        val done=CountDownLatch(1)
        var failure: Exception?=null
        instrumentation.runOnMainSync {
            com.berrou94.quranchromastudio.ExportEngine(context).exportVideoWithVerses(
                base.toString(),clips.first().uri.toString(),500L,1250L,explicitFile.absolutePath,{},
                { done.countDown() },{ failure=it;done.countDown() })
        }
        assertTrue(done.await(75,TimeUnit.SECONDS));assertNull(failure)
        val fileReader=MediaMetadataRetriever()
        try {
            fileReader.setDataSource(explicitFile.absolutePath)
            for((time,expected) in listOf(250000L to Color.BLUE,750000L to Color.RED,1500000L to Color.BLUE)) {
                val frame=requireNotNull(fileReader.getFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST))
                val pixel=frame.getPixel(frame.width/2,frame.height/2)
                assertTrue(kotlin.math.abs(Color.red(pixel)-Color.red(expected))<70)
                assertTrue(kotlin.math.abs(Color.blue(pixel)-Color.blue(expected))<70)
                frame.recycle()
            }
        } finally { fileReader.release();explicitFile.delete() }
        for (file in listOf(base,green)) context.contentResolver.delete(file,null,null)
    }
}
