package com.quran.chroma

import com.berrou94.quranchromastudio.R

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.widget.*
import android.text.InputType

data class VerseClip(val uri: Uri, val startMs: Long, val endMs: Long, val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f)

class VerseTimeline(private val context: Context) {
    private val clips = mutableListOf<VerseClip>()
    private val past = ArrayDeque<List<VerseClip>>()
    private val future = ArrayDeque<List<VerseClip>>()
    private fun remember() {
        if (past.size == 40) past.removeFirst()
        past.addLast(clips.toList())
        future.clear()
    }
    fun undo() { if (past.isNotEmpty()) { future.addLast(clips.toList()); clips.clear(); clips.addAll(past.removeLast()) } }
    fun redo() { if (future.isNotEmpty()) { past.addLast(clips.toList()); clips.clear(); clips.addAll(future.removeLast()) } }
    fun replace(old: VerseClip, updated: VerseClip) {
        val index = clips.indexOfFirst { it === old }
        if (index >= 0) { remember(); clips[index] = updated }
    }
    fun addBatch(batch: List<VerseClip>) { if(batch.isNotEmpty()) { remember();clips.addAll(batch) } }
    fun restore(clip: VerseClip) { clips.add(clip) }
    fun snapshot(): List<VerseClip> = clips.sortedBy { it.startMs }
    fun activeAt(ms: Long): VerseClip? = clips.asReversed().asSequence().filter { ms >= it.startMs && ms < it.endMs }.maxByOrNull { it.startMs }
    fun add(uri: Uri, position: Long) {
        val start = position.coerceAtLeast(0L)
        remember()
        clips.add(VerseClip(uri, start, start + 5000L))
    }
    fun show(position: () -> Long, seek: (Long) -> Unit, changed: () -> Unit, replaceImage: (VerseClip) -> Unit) {
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun refresh() {
            list.removeAllViews()
            snapshot().forEachIndexed { index, clip ->
                val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                row.addView(TextView(context).apply { text = "صورة الآية " + (index+1) + " | " + clip.startMs/1000.0 + " - " + clip.endMs/1000.0 + " ثانية" })
                fun button(label: String, action: () -> Unit) {
                    row.addView(Button(context).apply { text = label; setOnClickListener { action() } })
                }
                button(context.getString(R.string.ui_seek_to_start)) { seek(clip.startMs) }
                button(context.getString(R.string.ui_replace_image)) { replaceImage(clip) }
                button(context.getString(R.string.ui_position_and_scale)) {
                    val form = LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
                    fun slider(title: String, value: Int): SeekBar {
                        form.addView(TextView(context).apply { text=title })
                        return SeekBar(context).apply { max=200; progress=value; form.addView(this) }
                    }
                    val scale=slider(context.getString(R.string.ui_scale),(clip.scale*100).toInt())
                    val x=slider(context.getString(R.string.ui_horizontal),(100+clip.x*100).toInt())
                    val y=slider(context.getString(R.string.ui_vertical),(100+clip.y*100).toInt())
                    AlertDialog.Builder(context).setView(form).setPositiveButton(context.getString(R.string.ui_save)) { _,_ ->
                        replace(clip,clip.copy(scale=(scale.progress/100f).coerceAtLeast(.01f),
                            x=(x.progress-100)/100f,y=(y.progress-100)/100f))
                        changed();refresh()
                    }.setNegativeButton(context.getString(R.string.ui_cancel),null).show()
                }
                button(context.getString(R.string.ui_edit_timing)) {
                    val fields = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    fun field(label: String, value: Long): EditText {
                        fields.addView(TextView(context).apply { text = label })
                        return EditText(context).apply {
                            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            setText((value/1000.0).toString())
                            fields.addView(this)
                        }
                    }
                    val start = field(context.getString(R.string.ui_start_in_seconds), clip.startMs)
                    val end = field(context.getString(R.string.ui_end_in_seconds), clip.endMs)
                    val dialog = AlertDialog.Builder(context).setTitle(context.getString(R.string.ui_verse_timing)).setView(fields)
                        .setPositiveButton(context.getString(R.string.ui_save), null).setNegativeButton(context.getString(R.string.ui_cancel), null).create()
                    dialog.setOnShowListener {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                            val a = start.text.toString().toDoubleOrNull()
                            val b = end.text.toString().toDoubleOrNull()
                            if (a == null || b == null || !a.isFinite() || !b.isFinite() || a < 0 || b <= a || b > 86400) {
                                end.error = context.getString(R.string.ui_check_the_time_range)
                            } else {
                                replace(clip, clip.copy(startMs=(a*1000).toLong(), endMs=(b*1000).toLong()))
                                changed(); refresh(); dialog.dismiss()
                            }
                        }
                    }
                    dialog.show()
                }
                button(context.getString(R.string.ui_set_start_at_playhead)) {
                    val now = position()
                    if (now in 0 until clip.endMs) { replace(clip, clip.copy(startMs=now)); changed(); refresh() }
                }
                button(context.getString(R.string.ui_set_end_at_playhead)) {
                    val now = position()
                    if (now > clip.startMs) { replace(clip, clip.copy(endMs=now)); changed(); refresh() }
                    else Toast.makeText(context,context.getString(R.string.ui_end_must_follow_start),Toast.LENGTH_SHORT).show()
                }
                button(context.getString(R.string.ui_delete)) { remember(); clips.remove(clip); changed(); refresh() }
                list.addView(row)
            }
        }
        refresh()
        AlertDialog.Builder(context).setTitle(context.getString(R.string.ui_verse_timeline))
            .setView(ScrollView(context).apply { addView(list) })
            .setPositiveButton(context.getString(R.string.ui_close),null).show()
    }
}
