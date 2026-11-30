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
    private var previewFile: java.io.File? = null
    private var options = OutputSettings()
    private var sharedVideo: Uri? = null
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
        preview.findViewById<FrameLayout>(androidx.media3.ui.R.id.exo_content_frame).addView(verseImage, FrameLayout.LayoutParams(-1,-1))
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        player = ExoPlayer.Builder(this).build()
        preview.player = player
        status = TextView(this).apply { text = "اختر الفيديو الأساسي والكروما"; setTextColor(Color.WHITE) }
        root.addView(status)
        val strip = TimelineView(this, timeline, { if (showingBase) player?.currentPosition ?: 0L else 0L },
            { if (showingBase) player?.duration ?: 0L else 0L }, { if (showingBase) player?.seekTo(it) }, { saveProject() })
        root.addView(strip, LinearLayout.LayoutParams(-1, (56 * resources.displayMetrics.density).toInt()))
        val bar = LinearLayout(this)
        for ((label, action) in listOf<Pair<String, () -> Unit>>(
            "تكبير" to { strip.zoom(.5f) }, "تصغير" to { strip.zoom(2f) },
            "تراجع" to { timeline.undo(); saveProject() }, "إعادة" to { timeline.redo(); saveProject() })) {
            bar.addView(Button(this).apply { text = label; setOnClickListener { action() } }, LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(bar)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(tools) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun button(label: String, action: () -> Unit) {
            tools.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        button("منشئ صور الآيات") { player?.pause(); startActivityForResult(Intent(this, VerseCreatorActivity::class.java), 104) }
        button("اختيار الفيديو الأساسي") { pick(101) }
        button("اختيار الكروما") { pick(102) }
        button("معاينة الفيديو الأساسي") { base?.let { play(it) } }
        button("معاينة الكروما") { chroma?.let { play(it, true) } }
        button("إضافة صورة آية عند موضع التشغيل") {
            if (!showingBase) Toast.makeText(this,"شغّل الفيديو الأساسي أولاً",Toast.LENGTH_SHORT).show()
            else { player?.pause(); startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/png"
                addCategory(Intent.CATEGORY_OPENABLE)
            }, 103) }
        }
        button("الخط الزمني للآيات") {
            timeline.show({ player?.currentPosition ?: 0L }, { player?.seekTo(it) }, { saveProject() })
        }
        button("إعدادات الكروما") {
            val controls = ChromaSettingsView(this, settings) { settings = it }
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
        button("معاينة جميع الطبقات") {
            val source = base
            if (source != null && exporter == null) {
                player?.pause()
                val engine = VideoExporter(this)
                exporter = engine
                status.text = "جارٍ إعداد معاينة المونتاج…"
                try {
                    val composition = ChromaCompositor.create(this, source, chroma, settings, timeline.snapshot(), options.copy(height = 480))
                    engine.export(composition, { value ->
                        exporter = null
                        val uri = Uri.parse(value)
                        play(uri)
                        previewFile?.delete(); previewFile = uri.path?.let { java.io.File(it) }
                        status.text = "معاينة المونتاج"
                    }, { error -> exporter = null; status.text = error }, bitrate = 2_000_000, previewOnly = true)
                } catch (e: Exception) { exporter = null; status.text = e.message }
            }
        }
        button("جودة التصدير") {
            showOutputSettings(this, options, exportBitrate, if (showingBase) player?.duration ?: 0L else 0L) { updated, rate ->
                options = updated; exportBitrate = rate; saveProject()
            }
        }
        button("تصدير الفيديو") {
            val b = base
            val c = chroma
            if (b == null) {
                Toast.makeText(this, "اختر الفيديو الأساسي أولاً", Toast.LENGTH_SHORT).show()
            } else if (exporter == null) {
                player?.pause()
                status.text = "جارٍ تصدير الفيديو..."
                val engine = VideoExporter(this)
                exporter = engine
                try {
                    engine.export(ChromaCompositor.create(this, b, c, settings, timeline.snapshot(), options), { uri ->
                        exporter = null
                        sharedVideo = Uri.parse(uri)
                        status.text = "تم حفظ الفيديو"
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
        button("مشاركة آخر فيديو") {
            sharedVideo?.let { uri ->
                if (uri.scheme == "content") startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, null))
            } ?: Toast.makeText(this,"صدّر الفيديو أولاً",Toast.LENGTH_SHORT).show()
        }
        setContentView(root)
        restoreProject()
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
        if (requestCode == 104) {
            val name = data?.getStringExtra("verseFile") ?: return
            val file = java.io.File(java.io.File(filesDir, "verses"), java.io.File(name).name)
            if (file.isFile) timeline.add(Uri.fromFile(file), if (showingBase) player?.currentPosition ?: 0L else 0L)
            saveProject()
            return
        }
        val uri = data?.data ?: return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        if (requestCode == 103) {
            timeline.add(uri, player?.currentPosition ?: 0L)
            Toast.makeText(this,"تمت إضافة صورة الآية لمدة خمس ثوانٍ",Toast.LENGTH_SHORT).show()
            return
        }
        if (requestCode == 101) base = uri else if (requestCode == 102) chroma = uri else return
        status.text = "الفيديو الأساسي: " + (if (base != null) "تم الاختيار" else "غير محدد") + "\nالكروما: " + (if (chroma != null) "تم الاختيار" else "غير محددة")
        play(uri, requestCode == 102)
    }
    private fun play(uri: Uri, keyed: Boolean = false) {
        showingBase = uri == base && !keyed
        player?.apply { setMediaItem(MediaItem.fromUri(uri)); setVideoEffects(if (keyed) listOf(ChromaKeyEffect(settings.threshold, settings.softness, settings.keyColor, settings.opacity)) else emptyList()); prepare(); playWhenReady = true }
    }
    private fun saveProject() {
        val clips = org.json.JSONArray()
        for (clip in timeline.snapshot()) clips.put(org.json.JSONArray().put(clip.uri.toString()).put(clip.startMs).put(clip.endMs))
        getSharedPreferences("editor", MODE_PRIVATE).edit()
            .putString("base", base?.toString()).putString("chroma", chroma?.toString())
            .putInt("height", options.height).putInt("fps", options.fps).putInt("volume", options.volume)
            .putLong("fromMs", options.fromMs).putLong("toMs", options.toMs)
            .putString("lastExport", sharedVideo?.toString()).putInt("bitrate", exportBitrate).putString("clips", clips.toString())
            .putFloat("threshold", settings.threshold).putFloat("softness", settings.softness)
            .putFloat("scale", settings.scale).putFloat("x", settings.x).putFloat("y", settings.y)
            .putLong("offset", settings.offsetMs).putInt("keyColor", settings.keyColor).putFloat("opacity", settings.opacity).apply()
    }
    private fun restoreProject() {
        val prefs = getSharedPreferences("editor", MODE_PRIVATE)
        base = prefs.getString("base", null)?.let(Uri::parse)
        chroma = prefs.getString("chroma", null)?.let(Uri::parse)
        sharedVideo = prefs.getString("lastExport", null)?.let(Uri::parse)
        options = OutputSettings(prefs.getInt("height",0),prefs.getInt("fps",0),prefs.getInt("volume",100),
            prefs.getLong("fromMs",0),prefs.getLong("toMs",0))
        exportBitrate = prefs.getInt("bitrate", exportBitrate)
        settings = ChromaSettings(prefs.getFloat("threshold", .18f), prefs.getFloat("softness", .12f),
            prefs.getFloat("scale", 1f), prefs.getFloat("x", 0f), prefs.getFloat("y", 0f), prefs.getLong("offset", 0), prefs.getInt("keyColor", Color.GREEN), prefs.getFloat("opacity", 1f))
        val clips = org.json.JSONArray(prefs.getString("clips", "[]"))
        for (i in 0 until clips.length()) {
            val row = clips.getJSONArray(i)
            timeline.restore(VerseClip(Uri.parse(row.getString(0)), row.getLong(1), row.getLong(2)))
        }
        base?.let { play(it); player?.pause(); status.text = "تم فتح المشروع المحفوظ" }
    }
    override fun onStop() { saveProject(); player?.pause(); super.onStop() }
    override fun onDestroy() { handler.removeCallbacks(ticker); exporter?.cancel(); player?.release(); previewFile?.delete(); super.onDestroy() }
}
