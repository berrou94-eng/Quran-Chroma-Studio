package com.quran.chroma

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class CaptionBridge(private val owner: Activity, private val web: WebView, private val source: Uri) {
    private var worker: LocalSpeech?=null
    @Volatile private var closed=false
    private var stage: File?=null
    private val entries=JSONArray()
    @JavascriptInterface fun hasModel()=LocalSpeech.modelFile(owner).isFile
    private fun event(type:String, value:Any) {
        val payload=JSONObject().put("type",type).put("value",value)
        owner.runOnUiThread { if(!closed) web.evaluateJavascript("window.captionEvent && window.captionEvent($payload)",null) }
    }
    @JavascriptInterface @Synchronized fun start() {
        if(worker!=null || closed) return
        val active=LocalSpeech();worker=active
        Thread {
            try { event("result",active.run(owner,source) { event("status",it) }) }
            catch(e: Exception) { event("error",e.localizedMessage ?: "تعذّر إكمال التحليل") }
            catch(e: UnsatisfiedLinkError) { event("error","معمارية الهاتف غير مدعومة للتعرف المحلي") }
            finally { synchronized(this) { worker=null } }
        }.start()
    }
    @JavascriptInterface @Synchronized fun cancel() { worker?.cancel() }
    @JavascriptInterface @Synchronized fun begin():Boolean {
        if(closed) return false
        discard()
        val dir=File(File(owner.filesDir,"captions"),UUID.randomUUID().toString())
        if(!dir.mkdirs()) return false
        stage=dir
        return true
    }
    @JavascriptInterface @Synchronized fun append(data:String,start:Long,end:Long):Boolean {
        val dir=stage ?: return false
        if(start<0 || end<=start || entries.length()>=2000 || data.length>30000000 || !data.startsWith("data:image/png;base64,")) return false
        return runCatching {
            val name="${entries.length()}.png"
            File(dir,name).writeBytes(Base64.decode(data.substringAfter(','),Base64.DEFAULT))
            entries.put(JSONArray().put(name).put(start).put(end));true
        }.getOrDefault(false)
    }
    @JavascriptInterface @Synchronized fun commit():Boolean {
        val dir=stage ?: return false
        if(closed || entries.length()==0) return false
        File(dir,"clips.json").writeText(entries.toString())
        stage=null
        owner.runOnUiThread { owner.setResult(Activity.RESULT_OK,Intent().putExtra("captionSet",dir.name));owner.finish() }
        return true
    }
    @JavascriptInterface @Synchronized fun discard() {
        stage?.deleteRecursively();stage=null
        while(entries.length()>0) entries.remove(entries.length()-1)
    }
    @Synchronized fun destroy() { closed=true;cancel();discard() }
}
