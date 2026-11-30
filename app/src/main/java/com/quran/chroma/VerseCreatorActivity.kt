package com.quran.chroma

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.JavascriptInterface
import android.util.Base64
import android.content.ContentValues
import android.provider.MediaStore
import android.os.Build
import android.widget.Toast
import java.io.File

class VerseCreatorActivity : Activity() {
    private lateinit var web: WebView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        val loader = androidx.webkit.WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(this)).build()
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.host != "appassets.androidplatform.net"
        }
        web.addJavascriptInterface(Saver(), "AndroidPng")
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/verse-creator/index.html")
    }
    inner class Saver {
        @JavascriptInterface fun add(data: String) {
            if (data.length > 30000000 || !data.startsWith("data:image/png;base64,")) return
            try {
                val directory = File(filesDir, "verses").apply { mkdirs() }
                val file = File.createTempFile("ayah_", ".png", directory)
                file.writeBytes(Base64.decode(data.substringAfter(","), Base64.DEFAULT))
                runOnUiThread {
                    setResult(RESULT_OK, android.content.Intent().putExtra("verseFile", file.name))
                    finish()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this@VerseCreatorActivity, "تعذرت إضافة الصورة", Toast.LENGTH_SHORT).show() }
            }
        }
        @JavascriptInterface fun save(data: String): Boolean {
            if (data.length > 30000000 || !data.startsWith("data:image/png;base64,")) return false
            return try {
                val bytes = Base64.decode(data.substringAfter(","), Base64.DEFAULT)
                val name = "ayah_" + System.currentTimeMillis() + ".png"
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QuranChroma")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Save failed")
                    try {
                        contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Save failed")
                        contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                    } catch (e: Exception) { contentResolver.delete(uri, null, null); throw e }
                } else {
                    File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES) ?: filesDir, name).writeBytes(bytes)
                }
                true
            } catch (e: Exception) {
                false
            }
        }
    }
    override fun onDestroy() { web.removeJavascriptInterface("AndroidPng"); web.destroy(); super.onDestroy() }
}
