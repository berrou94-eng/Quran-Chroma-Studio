package com.quran.chroma

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.widget.*
import android.view.Gravity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@androidx.media3.common.util.UnstableApi
class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private var settings = ChromaSettings()
    private var exporter: VideoExporter? = null
    private var base: Uri? = null
    private var chroma: Uri? = null
    private lateinit var status: TextView
    private lateinit var preview: PlayerView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 48, 24, 24)
            setBackgroundColor(Color.rgb(16,25,20))
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }
        val title = TextView(this).apply {
            text = "استوديو الكروما القرآنية"
            textSize = 24f
            setTextColor(Color.rgb(212,180,119))
            gravity = Gravity.CENTER
        }
        root.addView(title)
        preview = PlayerView(this)
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))
        player = ExoPlayer.Builder(this).build()
        preview.player = player
        status = TextView(this).apply { text = "اختر الفيديو الأساسي والكروما"; setTextColor(Color.WHITE) }
        root.addView(status)
        fun button(label: String, action: () -> Unit) {
            root.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        button("منشئ صور الآيات") { startActivity(Intent(this, VerseCreatorActivity::class.java)) }
        button("اختيار الفيديو الأساسي") { pick(101) }
        button("اختيار الكروما") { pick(102) }
        button("معاينة الفيديو الأساسي") { base?.let { play(it) } }
        button("معاينة الكروما") { chroma?.let { play(it, true) } }
        button("إعدادات الكروما") {
            val controls = ChromaSettingsView(this) { settings = it }
            val scroll = ScrollView(this).apply { addView(controls) }
            android.app.AlertDialog.Builder(this)
                .setTitle("إعدادات الكروما")
                .setView(scroll)
                .setPositiveButton("تطبيق") { _, _ ->
                    chroma?.let { play(it, true) }
                }
                .setNegativeButton("إغلاق", null)
                .show()
        }
        button("تصدير الفيديو") {
            val b = base
            val c = chroma
            if (b == null || c == null) {
                Toast.makeText(this, "اختر الفيديو والكروما أولاً", Toast.LENGTH_SHORT).show()
            } else if (exporter == null) {
                player?.pause()
                status.text = "جارٍ تصدير الفيديو..."
                val engine = VideoExporter(this)
                exporter = engine
                try {
                    engine.export(ChromaCompositor.create(b, c, settings), { uri ->
                        exporter = null
                        status.text = "تم حفظ الفيديو: " + uri
                    }, { error ->
                        exporter = null
                        status.text = "تعذر التصدير: " + error
                    })
                } catch (e: Exception) {
                    exporter = null
                    status.text = e.message ?: "تعذر التصدير"
                }
            }
        }
        button("إلغاء التصدير") { exporter?.cancel(); exporter = null; status.text = "تم إلغاء التصدير" }
        setContentView(root)
    }
    private fun pick(code: Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "video/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }, code)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == 101) base = uri else if (requestCode == 102) chroma = uri else return
        status.text = "الفيديو الأساسي: " + (if (base != null) "تم الاختيار" else "غير محدد") + "\nالكروما: " + (if (chroma != null) "تم الاختيار" else "غير محددة")
        play(uri)
    }
    private fun play(uri: Uri, keyed: Boolean = false) {
        player?.apply { setMediaItem(MediaItem.fromUri(uri)); setVideoEffects(if (keyed) listOf(ChromaKeyEffect(settings.threshold, settings.softness)) else emptyList()); prepare(); playWhenReady = true }
    }
    override fun onStop() { player?.pause(); super.onStop() }
    override fun onDestroy() { exporter?.cancel(); player?.release(); super.onDestroy() }
}
