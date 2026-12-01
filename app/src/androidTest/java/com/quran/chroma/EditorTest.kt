package com.quran.chroma

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class EditorTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private fun launch(type: Class<out Activity>): Activity =
        instrumentation.startActivitySync(Intent(context,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun close(activity: Activity) {
        instrumentation.runOnMainSync { activity.finish() }
        instrumentation.waitForIdleSync()
    }
    private fun webView(view: View): WebView? {
        if(view is WebView) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) webView(view.getChildAt(i))?.let { return it }
        return null
    }
    private fun js(web: WebView, expression: String): String {
        var result=""
        val done=CountDownLatch(1)
        instrumentation.runOnMainSync { web.evaluateJavascript(expression) { result=it;done.countDown() } }
        assertTrue(done.await(10,TimeUnit.SECONDS))
        return result
    }

    private fun until(web: WebView, condition: String, timeoutMs:Long=30000) {
        val expiry=android.os.SystemClock.elapsedRealtime()+timeoutMs
        do {
            if(js(web,condition)=="true") return
            Thread.sleep(150)
        } while(android.os.SystemClock.elapsedRealtime()<expiry)
        fail("WebView condition failed: "+condition+" / "+js(web,"document.body.innerText.slice(-350)"))
    }

    @Test fun homeIconAndBothDestinationsOpen() {
        val home=launch(com.berrou94.quranchromastudio.MainActivity::class.java)
        fun findButton(view: View, text: String): View? {
            if(view is android.widget.Button && view.text.toString()==text) return view
            if(view is ViewGroup) for(i in 0 until view.childCount) findButton(view.getChildAt(i),text)?.let { return it }
            return null
        }
        try {
            assertNotNull(context.packageManager.getApplicationIcon(context.packageName))
            for((label,target) in listOf(
                com.berrou94.quranchromastudio.R.string.open_creator to VerseCreatorActivity::class.java,
                com.berrou94.quranchromastudio.R.string.open_editor to MainActivity::class.java)) {
                val monitor=instrumentation.addMonitor(target.name,null,false)
                instrumentation.runOnMainSync { requireNotNull(findButton(home.window.decorView,context.getString(label))).performClick() }
                val destination=requireNotNull(instrumentation.waitForMonitorWithTimeout(monitor,10000))
                instrumentation.removeMonitor(monitor)
                close(destination)
            }
        } finally { close(home) }
    }

    @Test fun localCreatorOpensAndRestoresProjectTiming() {
        val editorPrefs=context.getSharedPreferences("editor",Context.MODE_PRIVATE)
        editorPrefs.edit().clear().putString("clips","[[\"content://test/verse\",1000,3500,0.75,0.2,-0.3]]").commit()
        val activity=launch(MainActivity::class.java)
        close(activity)
        val restart=launch(MainActivity::class.java)
        close(restart)
        val clip=org.json.JSONArray(editorPrefs.getString("clips","[]")).getJSONArray(0)
        assertEquals(1000L,clip.getLong(1));assertEquals(3500L,clip.getLong(2))
        assertEquals(.75,clip.getDouble(3),.0001)
        editorPrefs.edit().clear().commit()

        val pcmSource=java.io.File(context.cacheDir,"captions-recitation.mp3")
        fun fixture(name:String,file:java.io.File) {
            val fd=instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/$name")
            android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        fixture("qcs-speech-model.bin",LocalSpeech.modelFile(context))
        fixture("qcs-recitation.mp3",pcmSource)
        val creator=instrumentation.startActivitySync(Intent(context,VerseCreatorActivity::class.java)
            .putExtra("captionSource",android.net.Uri.fromFile(pcmSource).toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            lateinit var web: WebView
            instrumentation.runOnMainSync { web=requireNotNull(webView(creator.window.decorView)) }
            until(web,"Boolean(document.getElementById('download') && document.getElementById('download').onclick)")
            assertEquals("\"warsh\"",js(web,"document.getElementById('layout').value"))
            assertEquals("114",js(web,"document.getElementById('chapter').options.length"))
            assertEquals("true",js(web,"typeof AndroidPng.save === 'function' && typeof caches !== 'undefined'"))
            // Serve CI-downloaded original files over the same request URLs and block all other remote requests.
            // This exercises WebView CORS, package checks, Canvas, CacheStorage and the native PNG bridge.
            val loader=androidx.webkit.WebViewAssetLoader.Builder().addPathHandler("/assets/",
                androidx.webkit.WebViewAssetLoader.AssetsPathHandler(context)).build()
            var requests=0
            instrumentation.runOnMainSync {
                web.webViewClient=object:android.webkit.WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, req: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                        loader.shouldInterceptRequest(req.url)?.let { return it }
                        val name=req.url.lastPathSegment.orEmpty()
                        if(req.url.host=="raw.githubusercontent.com" && name.matches(Regex("[A-Za-z0-9.-]+"))) {
                            val data=runCatching { instrumentation.context.assets.open("quran-fixtures/"+name) }.getOrNull()
                            if(data!=null) {
                                synchronized(this@EditorTest) { requests++ }
                                return android.webkit.WebResourceResponse("application/octet-stream",null,200,"OK",
                                    mapOf("Access-Control-Allow-Origin" to "*"),data)
                            }
                        }
                        return android.webkit.WebResourceResponse("text/plain","utf-8",404,"Unavailable",emptyMap(),null)
                    }
                }
            }
            for(layout in listOf("warsh","madinah-1439")) {
                js(web,"document.getElementById('layout').value='$layout'; document.getElementById('layout').onchange();")
                until(web,"!document.getElementById('download').disabled")
                js(web,"document.getElementById('download').click()")
                until(web,"!document.getElementById('save').disabled")
                js(web,"document.getElementById('chapter').value='27'; document.getElementById('verse').value='17'; document.getElementById('verse').oninput()")
                val pixels=js(web,"(function(){var c=document.getElementById('out'),p=c.getContext('2d').getImageData(0,0,c.width,c.height).data,n=0;for(var i=3;i<p.length;i+=4){if(p[i]>128)n++}return n>100 && p[3]===0})()")
                assertEquals("ink and transparent background for "+layout,"true",pixels)
                assertEquals("true",js(web,"AndroidPng.save(document.getElementById('out').toDataURL('image/png'))"))
            }
            val before=requests
            js(web,"window.previousCaptionDocument=true")
            instrumentation.runOnMainSync { web.reload() }
            until(web,"!window.previousCaptionDocument && Boolean(document.getElementById('save') && !document.getElementById('save').disabled)")
            assertEquals(before,requests)
            until(web,"document.readyState==='complete' && document.getElementById('auto-start').onclick && !document.getElementById('save').disabled ? true : false")
            js(web,"window.addEventListener('error',function(e){document.getElementById('auto-info').textContent=e.message})")
            js(web,"document.getElementById('auto-start').click()")
            until(web,"!document.getElementById('auto-start').disabled && document.getElementById('auto-info').innerText.length>0",150000)
            // A conservative recognizer may request the surah. Exercise the documented review path.
            if(js(web,"document.getElementById('auto-info').innerText.includes('لم تتضح السورة')")=="true") {
                js(web,"document.getElementById('chapter').value='112'; document.getElementById('chapter').dispatchEvent(new Event('change'))")
            }
            until(web,"document.getElementById('auto-review').children.length>0")
            assertEquals("\"112\"",js(web,"document.getElementById('chapter').value"))
            assertEquals("\"1\"",js(web,"document.querySelectorAll('#auto-review input')[1].value"))
            js(web,"document.getElementById('preset').value='lower';document.getElementById('preset').onchange()")
            js(web,"document.getElementById('auto-apply').click()")
            val dir=java.io.File(context.filesDir,"captions")
            val deadline=android.os.SystemClock.elapsedRealtime()+10000
            while(dir.listFiles()?.none { java.io.File(it,"clips.json").isFile }!=false && android.os.SystemClock.elapsedRealtime()<deadline) Thread.sleep(100)
            val batch=requireNotNull(dir.listFiles()?.firstOrNull { java.io.File(it,"clips.json").isFile })
            val entry=org.json.JSONArray(java.io.File(batch,"clips.json").readText()).getJSONArray(0)
            assertTrue(entry.getLong(2)>entry.getLong(1))
            assertTrue(java.io.File(batch,entry.getString(0)).length()>1000)
        } finally { if(!creator.isFinishing) close(creator) }
    }
}
