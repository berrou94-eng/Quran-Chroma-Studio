package com.quran.chroma

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SpeechTest {
    @Test fun recognizeArabicFromRecordedMp3() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        fun fixture(name:String,file:File) {
            val fd=instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/$name")
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        val model=LocalSpeech.modelFile(context)
        fixture("qcs-speech-model.bin",model)
        assertEquals(LocalSpeech.MODEL_BYTES,model.length())
        val audio=File(context.cacheDir,"speech-fixture.mp3")
        fixture("qcs-recitation.mp3",audio)
        val uri=Uri.fromFile(audio)
        val baselineStart=android.os.SystemClock.elapsedRealtime()
        LocalSpeech(fitContext=false).run(context,uri) {}
        val baselineMs=android.os.SystemClock.elapsedRealtime()-baselineStart
        val optimizedStart=android.os.SystemClock.elapsedRealtime()
        val output=LocalSpeech().run(context,uri) {}
        val optimizedMs=android.os.SystemClock.elapsedRealtime()-optimizedStart
        android.util.Log.i("QuranSpeechBench","baselineMs=$baselineMs optimizedMs=$optimizedMs")
        val text=(0 until output.length()).joinToString(" ") { output.getJSONArray(it).getString(2) }
        android.util.Log.i("QuranSpeechTest","transcript=$text segments=$output")
        val plain=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFKD).replace(Regex("\\p{M}+"),"")
        assertTrue("Recognized: $text", listOf("قل","هو","الله","احد").count { plain.contains(it) }>=2)
        assertTrue(output.getJSONArray(0).getLong(1)>output.getJSONArray(0).getLong(0))
    }
}
