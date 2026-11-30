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

        val creator=launch(VerseCreatorActivity::class.java)
        try {
            lateinit var web: WebView
            instrumentation.runOnMainSync { web=requireNotNull(webView(creator.window.decorView)) }
            val end=android.os.SystemClock.elapsedRealtime()+30000
            while(js(web,"Boolean(document.getElementById('download') && document.getElementById('download').onclick)")!="true" &&
                android.os.SystemClock.elapsedRealtime()<end) Thread.sleep(200)
            assertEquals("true",js(web,"Boolean(document.getElementById('download').onclick)"))
            assertEquals("\"warsh\"",js(web,"document.getElementById('layout').value"))
            assertEquals("114",js(web,"document.getElementById('chapter').options.length"))
            assertEquals("true",js(web,"typeof AndroidPng.save === 'function' && typeof caches !== 'undefined'"))
        } finally { close(creator) }
    }
}
