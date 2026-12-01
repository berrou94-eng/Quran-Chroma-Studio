package com.quran.chroma

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import javax.net.ssl.HttpsURLConnection

/** All recognition runs on the audio track selected in the editor. Only model weights are downloaded. */
class LocalSpeech(private val fitContext: Boolean = true) {
    private external fun open(path: String): Long
    private external fun recognize(handle: Long, pcm: FloatArray, count: Int, fitContext: Boolean): ByteArray?
    private external fun close(handle: Long)
    private external fun stop(handle: Long)
    private var handle = 0L
    @Volatile private var cancelled = false
    @Synchronized fun cancel() { cancelled=true; if(handle!=0L) stop(handle) }
    private fun checkActive() { if(cancelled) throw CancellationException() }

    fun run(context: Context, source: Uri, report: (String) -> Unit): JSONArray {
        val model = modelFile(context)
        if(!model.isFile) download(model,report)
        checkActive()
        System.loadLibrary("quran_speech")
        val h=open(model.absolutePath)
        require(h!=0L) { "تعذر فتح نموذج التعرف؛ تحقق من المساحة والذاكرة" }
        synchronized(this) { handle=h }
        val segments=JSONArray()
        try {
            decode(context,source) { pcm,count,offset ->
                checkActive()
                report("تحليل التلاوة عند الثانية ${offset/1000}…")
                // A digital mute contains no speech. Test for exact silence so a quiet recitation is preserved.
                if ((0 until count).all { pcm[it] == 0f }) return@decode
                val bytes=recognize(h,pcm,count,fitContext)
                checkActive()
                requireNotNull(bytes) { "تعذرت معالجة الصوت" }
                val duration=count*1000L/16000
                for(line in bytes.toString(Charsets.UTF_8).lineSequence()) {
                    val fields=line.split('\t',limit=4)
                    if(fields.size!=4) continue
                    val start=fields[0].toLong().coerceIn(0,duration)
                    val end=fields[1].toLong().coerceIn(0,duration)
                    if(end<=start || fields[3].isBlank()) continue
                    val words=JSONArray()
                    for (pair in fields[2].split(',').filter { it.isNotEmpty() }) {
                        val bounds=pair.split(':')
                        val a=bounds.first().toLong()
                        val b=bounds.last().toLong()
                        words.put(JSONArray().put(if(a<0) -1L else offset+a.coerceIn(start,end))
                            .put(if(b<0) -1L else offset+b.coerceIn(start,end)))
                    }
                    segments.put(JSONArray().put(offset+start).put(offset+end).put(fields[3].trim()).put(words))
                }
            }
        } finally { synchronized(this) { handle=0L;close(h) } }
        return segments
    }

    private fun download(file: File,report:(String)->Unit) {
        val temporary=File.createTempFile("speech-", ".part", file.parentFile)
        val connection=URL(MODEL_URL).openConnection() as HttpsURLConnection
        connection.connectTimeout=20000; connection.readTimeout=30000
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            var total=0L; var last=-1
            connection.inputStream.use { input -> temporary.outputStream().use { output ->
                val buffer=ByteArray(65536)
                while(true) {
                    checkActive()
                    val n=input.read(buffer); if(n<0) break
                    total+=n; require(total<=MODEL_BYTES)
                    digest.update(buffer,0,n);output.write(buffer,0,n)
                    val percent=(100*total/MODEL_BYTES).toInt()
                    if(percent!=last) { report("تنزيل نموذج العربية: $percent%");last=percent }
                }
            } }
            require(total==MODEL_BYTES && digest.digest().joinToString("") { "%02x".format(it) }==MODEL_SHA) { "تعذر التحقق من ملف النموذج" }
            checkActive(); check(temporary.renameTo(file) || file.isFile)
        } finally { connection.disconnect();temporary.delete() }
    }

    private fun decode(context: Context,uri: Uri,chunk:(FloatArray,Int,Long)->Unit) {
        val extractor=MediaExtractor()
        var codec:MediaCodec?=null
        try {
            extractor.setDataSource(context,uri,null)
            val track=(0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true }
                ?: error("لم يُعثر على مسار صوتي")
            extractor.selectTrack(track)
            val format=extractor.getTrackFormat(track)
            val decoder=MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec=decoder; decoder.configure(format,null,null,0);decoder.start()
            var rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding=AudioFormat.ENCODING_PCM_16BIT
            val info=MediaCodec.BufferInfo()
            val pcm=FloatArray(16000*24)
            var used=0;var phase=0;var startMs=0L;var expectedUs=-1L
            fun flush() { if(used>0) { chunk(pcm,used,startMs);used=0 } }
            var inputDone=false
            while(true) {
                checkActive()
                if(!inputDone) {
                    val index=decoder.dequeueInputBuffer(10000)
                    if(index>=0) {
                        val input=requireNotNull(decoder.getInputBuffer(index));input.clear()
                        val n=extractor.readSampleData(input,0)
                        inputDone=n<0
                        decoder.queueInputBuffer(index,0,n.coerceAtLeast(0),if(inputDone) 0L else extractor.sampleTime,
                            if(inputDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if(!inputDone) extractor.advance()
                    }
                }
                val index=decoder.dequeueOutputBuffer(info,10000)
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f=decoder.outputFormat;rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    encoding=if(f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    require(encoding==AudioFormat.ENCODING_PCM_FLOAT || encoding==AudioFormat.ENCODING_PCM_16BIT) { "تنسيق PCM غير مدعوم" }
                }
                if(index<0) continue
                if(info.size>0) {
                    val output=requireNotNull(decoder.getOutputBuffer(index)).order(ByteOrder.nativeOrder())
                    output.position(info.offset);output.limit(info.offset+info.size)
                    val width=if(encoding==AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                    val frames=info.size/(channels*width)
                    if(expectedUs>=0 && kotlin.math.abs(info.presentationTimeUs-expectedUs)>100000) { flush();phase=0 }
                    for(i in 0 until frames) {
                        var sample=0f
                        repeat(channels) { sample+=if(width==4) output.float else output.short/32768f }
                        phase+=16000
                        while(phase>=rate) {
                            phase-=rate
                            if(used==0) startMs=(info.presentationTimeUs+i*1000000L/rate).coerceAtLeast(0L)/1000
                            pcm[used++]=sample/channels
                            if(used==pcm.size) flush()
                        }
                    }
                    expectedUs=info.presentationTimeUs+frames*1000000L/rate
                }
                decoder.releaseOutputBuffer(index,false)
                if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0) break
            }
            flush()
        } finally { codec?.release();extractor.release() }
    }

    companion object {
        const val MODEL_BYTES=147951465L
        const val MODEL_SHA="60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe"
        const val MODEL_URL="https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin"
        fun modelFile(context: Context)=File(context.noBackupFilesDir,"whisper-base-${MODEL_SHA.take(12)}.bin")
    }
}
