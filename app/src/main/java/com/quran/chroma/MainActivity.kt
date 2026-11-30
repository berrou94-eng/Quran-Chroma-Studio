package com.quran.chroma

import com.berrou94.quranchromastudio.R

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
    private var recitation: Uri? = null
    private var chroma: Uri? = null
    private lateinit var status: TextView
    private lateinit var preview: PlayerView
    private lateinit var timeline: VerseTimeline
    private lateinit var verseImage: ImageView
    private var replacing: VerseClip? = null
    private var showingBase = false
    private var visibleVerse: Uri? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val active = if (showingBase) timeline.activeAt(player?.currentPosition ?: 0L) else null
            val uri = active?.uri
            verseImage.scaleX = active?.scale ?: 1f
            verseImage.scaleY = verseImage.scaleX
            verseImage.translationX = (active?.x ?: 0f) * verseImage.width/2
            verseImage.translationY = -(active?.y ?: 0f) * verseImage.height/2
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
            layoutDirection = resources.configuration.layoutDirection
        }
        val title = TextView(this).apply {
            text = this@MainActivity.getString(R.string.ui_quran_chroma_studio)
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
        status = TextView(this).apply { text = this@MainActivity.getString(R.string.ui_choose_a_base_video); setTextColor(Color.WHITE) }
        root.addView(status)
        val strip = TimelineView(this, timeline, { if (showingBase) player?.currentPosition ?: 0L else 0L },
            { if (showingBase) player?.duration ?: 0L else 0L }, { if (showingBase) player?.seekTo(it) }, { saveProject() })
        root.addView(strip, LinearLayout.LayoutParams(-1, (56 * resources.displayMetrics.density).toInt()))
        val bar = LinearLayout(this)
        for ((label, action) in listOf<Pair<String, () -> Unit>>(
            this@MainActivity.getString(R.string.ui_zoom_in) to { strip.zoom(.5f) }, this@MainActivity.getString(R.string.ui_zoom_out) to { strip.zoom(2f) },
            this@MainActivity.getString(R.string.ui_undo) to { timeline.undo(); saveProject() }, this@MainActivity.getString(R.string.ui_redo) to { timeline.redo(); saveProject() })) {
            bar.addView(Button(this).apply { text = label; setOnClickListener { action() } }, LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(bar)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(tools) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
        var row = LinearLayout(this)
        var count = 0
        fun button(label: String, icon: String, action: () -> Unit) {
            if (count++ % 2 == 0) { row = LinearLayout(this); tools.addView(row) }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6),dp(6),dp(6),dp(6))
                minimumHeight = dp(74)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.rgb(28,55,46)); cornerRadius = dp(12).toFloat()
                }
                isFocusable = true; contentDescription = label
                setOnClickListener { action() }
            }
            card.addView(TextView(this).apply { text = icon; typeface = androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.material_symbols)
                textSize = 23f; setTextColor(Color.rgb(125,218,182)); importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            card.addView(TextView(this).apply { text = label; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 15f })
            row.addView(card,LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(3),dp(3),dp(3),dp(3)) })
        }
        button(this@MainActivity.getString(R.string.ui_verse_creator), "auto_stories") { player?.pause(); startActivityForResult(Intent(this, VerseCreatorActivity::class.java), 104) }
        button(getString(R.string.auto_captions), "auto_stories") {
            val source=recitation ?: base
            if(source==null) Toast.makeText(this,getString(R.string.ui_select_a_base_video_first),Toast.LENGTH_SHORT).show()
            else {
                player?.pause()
                startActivityForResult(Intent(this,VerseCreatorActivity::class.java).putExtra("captionSource",source.toString()),107)
            }
        }
        button(this@MainActivity.getString(R.string.ui_base_video), "movie") { pick(101) }
        button(getString(R.string.recitation_track), "layers") {
            android.app.AlertDialog.Builder(this).setItems(arrayOf(getString(R.string.choose_audio),getString(R.string.original_audio))) { _, which ->
                if(which==0) pick(106) else { recitation=null; saveProject(); base?.let { play(it) } }
            }.show()
        }
        button(this@MainActivity.getString(R.string.ui_chroma_clip), "layers") { pick(102) }
        button(this@MainActivity.getString(R.string.ui_play_base_video), "play_arrow") { base?.let { play(it) } }
        button(this@MainActivity.getString(R.string.ui_preview_chroma), "preview") { chroma?.let { play(it, true) } }
        button(this@MainActivity.getString(R.string.ui_insert_verse_at_playhead), "add_photo_alternate") {
            if (!showingBase) Toast.makeText(this,this@MainActivity.getString(R.string.ui_play_the_base_video_first),Toast.LENGTH_SHORT).show()
            else { player?.pause(); startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "image/png"
                addCategory(Intent.CATEGORY_OPENABLE)
            }, 103) }
        }
        button(this@MainActivity.getString(R.string.ui_verse_timeline), "timeline") {
            timeline.show({ player?.currentPosition ?: 0L }, { player?.seekTo(it) }, { saveProject() }) { clip ->
                replacing = clip
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="image/png"; addCategory(Intent.CATEGORY_OPENABLE) },105)
            }
        }
        button(this@MainActivity.getString(R.string.ui_chroma_settings), "colorize") {
            val controls = ChromaSettingsView(this, settings) { settings = it }
            val scroll = ScrollView(this).apply { addView(controls) }
            android.app.AlertDialog.Builder(this)
                .setTitle(this@MainActivity.getString(R.string.ui_chroma_settings))
                .setView(scroll)
                .setPositiveButton(this@MainActivity.getString(R.string.ui_apply)) { _, _ ->
                    chroma?.let { play(it, true) }
                }
                .setNegativeButton(this@MainActivity.getString(R.string.ui_close), null)
                .show()
        }
        button(this@MainActivity.getString(R.string.ui_preview_all_layers), "preview") {
            val source = base
            if (source != null && exporter == null) {
                player?.pause()
                val engine = com.berrou94.quranchromastudio.ExportEngine(this)
                exporter = engine
                status.text = this@MainActivity.getString(R.string.ui_rendering_preview)
                try {
                    val composition = ChromaCompositor.create(this, source, chroma, settings, timeline.snapshot(), options.copy(height = 480),recitation)
                    engine.export(composition, { value ->
                        exporter = null
                        val uri = Uri.parse(value)
                        play(uri)
                        previewFile?.delete(); previewFile = uri.path?.let { java.io.File(it) }
                        status.text = this@MainActivity.getString(R.string.ui_edit_preview)
                    }, { error -> exporter = null; status.text = error }, bitrate = 2_000_000, previewOnly = true)
                } catch (e: Exception) { exporter = null; status.text = e.message }
            }
        }
        button(this@MainActivity.getString(R.string.ui_export_settings), "high_quality") {
            showOutputSettings(this, options, exportBitrate, if (showingBase) player?.duration ?: 0L else 0L) { updated, rate ->
                options = updated; exportBitrate = rate; saveProject()
            }
        }
        button(this@MainActivity.getString(R.string.ui_export_video), "download") {
            val b = base
            val c = chroma
            if (b == null) {
                Toast.makeText(this, this@MainActivity.getString(R.string.ui_select_a_base_video_first), Toast.LENGTH_SHORT).show()
            } else if (exporter == null) {
                player?.pause()
                status.text = this@MainActivity.getString(R.string.ui_exporting_video)
                val engine = com.berrou94.quranchromastudio.ExportEngine(this)
                exporter = engine
                try {
                    engine.export(ChromaCompositor.create(this, b, c, settings, timeline.snapshot(), options,recitation), { uri ->
                        exporter = null
                        sharedVideo = Uri.parse(uri)
                        status.text = this@MainActivity.getString(R.string.ui_video_saved)
                    }, { error ->
                        exporter = null
                        status.text = "تعذر التصدير: " + error
                    }, bitrate = exportBitrate, progress = { percent -> status.text = "جارٍ تصدير الفيديو: $percent%" })
                } catch (e: Exception) {
                    exporter = null
                    status.text = e.message ?: this@MainActivity.getString(R.string.ui_export_failed)
                }
            }
        }
        button(this@MainActivity.getString(R.string.ui_cancel_export), "close") { exporter?.cancel(); exporter = null; status.text = this@MainActivity.getString(R.string.ui_export_cancelled) }
        button(this@MainActivity.getString(R.string.ui_share_last_export), "share") {
            sharedVideo?.let { uri ->
                if (uri.scheme == "content") startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, null))
            } ?: Toast.makeText(this,this@MainActivity.getString(R.string.ui_export_a_video_first),Toast.LENGTH_SHORT).show()
        }
        setContentView(root)
        restoreProject()
        intent.getStringExtra("verseFile")?.let { name ->
            val file=java.io.File(java.io.File(filesDir,"verses"),java.io.File(name).name)
            if (file.isFile) { timeline.add(Uri.fromFile(file),0L);saveProject() }
            intent.removeExtra("verseFile")
        }
        handler.post(ticker)
    }
    private fun pick(code: Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = if (code == 106) "audio/*" else "video/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }, code)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if(requestCode==107) {
            val id=data?.getStringExtra("captionSet") ?: return
            if(runCatching { java.util.UUID.fromString(id) }.isFailure) return
            val dir=java.io.File(java.io.File(filesDir,"captions"),id)
            runCatching {
                val rows=org.json.JSONArray(java.io.File(dir,"clips.json").readText())
                val batch=(0 until rows.length()).map { i ->
                    val row=rows.getJSONArray(i)
                    val file=java.io.File(dir,"$i.png")
                    require(row.getString(0)==file.name && file.isFile)
                    VerseClip(Uri.fromFile(file), row.getLong(1), row.getLong(2))
                }
                timeline.addBatch(batch);saveProject()
                status.text=getString(R.string.captions_added,batch.size)
            }.onFailure { status.text=it.localizedMessage }
            return
        }
        if (requestCode == 104) {
            val name = data?.getStringExtra("verseFile") ?: return
            val file = java.io.File(java.io.File(filesDir, "verses"), java.io.File(name).name)
            if (file.isFile) timeline.add(Uri.fromFile(file), if (showingBase) player?.currentPosition ?: 0L else 0L)
            saveProject()
            return
        }
        val uri = data?.data ?: return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        if(requestCode == 106) { recitation=uri; saveProject(); base?.let { play(it) }; return }
        if (requestCode == 105) {
            replacing?.let { timeline.replace(it,it.copy(uri=uri)); saveProject() }; replacing=null; return
        }
        if (requestCode == 103) {
            timeline.add(uri, player?.currentPosition ?: 0L)
            Toast.makeText(this,this@MainActivity.getString(R.string.ui_verse_inserted_for_five_seconds),Toast.LENGTH_SHORT).show()
            return
        }
        if (requestCode == 101) base = uri else if (requestCode == 102) chroma = uri else return
        status.text = "الفيديو الأساسي: " + (if (base != null) this@MainActivity.getString(R.string.ui_selected) else this@MainActivity.getString(R.string.ui_none)) + "\nالكروما: " + (if (chroma != null) this@MainActivity.getString(R.string.ui_selected) else this@MainActivity.getString(R.string.ui_none))
        play(uri, requestCode == 102)
    }
    private fun play(uri: Uri, keyed: Boolean = false) {
        showingBase = uri == base && !keyed
        player?.apply {
            val audio = recitation
            if (showingBase && audio != null) {
                val sources = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this@MainActivity)
                val video = androidx.media3.exoplayer.source.FilteringMediaSource(
                    sources.createMediaSource(MediaItem.fromUri(uri)), androidx.media3.common.C.TRACK_TYPE_VIDEO)
                val sound = androidx.media3.exoplayer.source.FilteringMediaSource(
                    sources.createMediaSource(MediaItem.fromUri(audio)), androidx.media3.common.C.TRACK_TYPE_AUDIO)
                setMediaSource(androidx.media3.exoplayer.source.MergingMediaSource(video,sound))
            } else setMediaItem(MediaItem.fromUri(uri))
            setVideoEffects(if (keyed) listOf(ChromaKeyEffect(settings.threshold,settings.softness,settings.keyColor,settings.opacity)) else emptyList())
            prepare(); playWhenReady=true
        }
    }
    private fun saveProject() {
        val clips = org.json.JSONArray()
        for (clip in timeline.snapshot()) clips.put(org.json.JSONArray().put(clip.uri.toString()).put(clip.startMs).put(clip.endMs).put(clip.scale.toDouble()).put(clip.x.toDouble()).put(clip.y.toDouble()))
        getSharedPreferences("editor", MODE_PRIVATE).edit()
            .putString("recitation",recitation?.toString()).putString("base", base?.toString()).putString("chroma", chroma?.toString())
            .putInt("height", options.height).putInt("fps", options.fps).putInt("volume", options.volume)
            .putLong("fromMs", options.fromMs).putLong("toMs", options.toMs)
            .putString("lastExport", sharedVideo?.toString()).putInt("bitrate", exportBitrate).putString("clips", clips.toString())
            .putFloat("threshold", settings.threshold).putFloat("softness", settings.softness)
            .putFloat("scale", settings.scale).putFloat("x", settings.x).putFloat("y", settings.y)
            .putLong("offset", settings.offsetMs).putInt("keyColor", settings.keyColor).putFloat("opacity", settings.opacity).apply()
    }
    private fun restoreProject() {
        val prefs = getSharedPreferences("editor", MODE_PRIVATE)
        recitation=prefs.getString("recitation",null)?.let(Uri::parse)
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
            timeline.restore(VerseClip(Uri.parse(row.getString(0)), row.getLong(1), row.getLong(2),row.optDouble(3,1.0).toFloat(),row.optDouble(4,0.0).toFloat(),row.optDouble(5,0.0).toFloat()))
        }
        base?.let { play(it); player?.pause(); status.text = this@MainActivity.getString(R.string.ui_saved_project_opened) }
    }
    override fun onStop() { saveProject(); player?.pause(); super.onStop() }
    override fun onDestroy() { handler.removeCallbacks(ticker); exporter?.cancel(); player?.release(); previewFile?.delete(); super.onDestroy() }
}
