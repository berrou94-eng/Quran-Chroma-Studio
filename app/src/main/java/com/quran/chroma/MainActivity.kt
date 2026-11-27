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
    private var exportBitrate = 8_000_000
    private var base: Uri? = null
    private var chroma: Uri? = null
    private lateinit var status: TextView
    private lateinit var preview: PlayerView
    private lateinit var timeline: VerseTimeline
    private lateinit var verseImage: ImageView
    private var showingBase = false
    private var visibleVerse: Uri? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val uri = if (showingBase) timeline.activeAt(player?.currentPosition ?: 0L)?.uri else null
            if (uri != visibleVerse) {
                visibleVerse = uri
                verseImage.setImageURI(uri)
            }
            handler.postDelayed(this, 80)
        }
    }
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
        timeline = VerseTimeline(this)
        verseImage = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val stage = FrameLayout(this)
        stage.addView(preview, FrameLayout.LayoutParams(-1,-1))
        stage.addView(verseImage, FrameLayout.LayoutParams(-1,-1))
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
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
        button("إضافة صورة آية عند موضع التشغيل") {
            if (!showingBase) Toast.makeText(this,"شغّل الفيديو الأساسي أولاً",Toast.LENGTH_SHORT).show()
            else startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/png"
                addCategory(Intent.CATEGORY_OPENABLE)
            }, 103)
        }
        button("الخط الزمني للآيات") {
            timeline.show({ player?.currentPosition ?: 0L }, { player?.seekTo(it) }, {})
        }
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
        button("جودة التصدير") {
            val labels = arrayOf("عالية — 8 Mbps", "متوسطة — 4 Mbps", "حجم صغير — 2 Mbps")
            val rates = intArrayOf(8_000_000, 4_000_000, 2_000_000)
            android.app.AlertDialog.Builder(this).setTitle("معدل بت الفيديو")
                .setSingleChoiceItems(labels, rates.indexOf(exportBitrate)) { dialog, index ->
                    exportBitrate = rates[index]
                    dialog.dismiss()
                }.setNegativeButton("إلغاء", null).show()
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
                    }, bitrate = exportBitrate, progress = { percent -> status.text = "جارٍ تصدير الفيديو: $percent%" })
                } catch (e: Exception) {
                    exporter = null
                    status.text = e.message ?: "تعذر التصدير"
                }
            }
        }
        button("إلغاء التصدير") { exporter?.cancel(); exporter = null; status.text = "تم إلغاء التصدير" }
        setContentView(root)
        handler.post(ticker)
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
        if (requestCode == 103) {
            timeline.add(uri, player?.currentPosition ?: 0L)
            Toast.makeText(this,"تمت إضافة صورة الآية لمدة خمس ثوانٍ",Toast.LENGTH_SHORT).show()
            return
        }
        if (requestCode == 101) base = uri else if (requestCode == 102) chroma = uri else return
        status.text = "الفيديو الأساسي: " + (if (base != null) "تم الاختيار" else "غير محدد") + "\nالكروما: " + (if (chroma != null) "تم الاختيار" else "غير محددة")
        play(uri)
    }
    private fun play(uri: Uri, keyed: Boolean = false) {
        showingBase = uri == base && !keyed
        player?.apply { setMediaItem(MediaItem.fromUri(uri)); setVideoEffects(if (keyed) listOf(ChromaKeyEffect(settings.threshold, settings.softness)) else emptyList()); prepare(); playWhenReady = true }
    }
    override fun onStop() { player?.pause(); super.onStop() }
    override fun onDestroy() { handler.removeCallbacks(ticker); exporter?.cancel(); player?.release(); super.onDestroy() }
}
