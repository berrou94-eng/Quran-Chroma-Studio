package com.quran.chroma

import com.berrou94.quranchromastudio.R

import android.content.Context
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.graphics.Color

data class ChromaSettings(
    val threshold: Float = 0.18f,
    val softness: Float = 0.12f,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val offsetMs: Long = 0L,
    val keyColor: Int = Color.GREEN,
    val opacity: Float = 1f
)

class ChromaSettingsView(context: Context, initialSettings: ChromaSettings, private val changed: (ChromaSettings) -> Unit) : LinearLayout(context) {
    var settings = initialSettings
        private set
    init {
        orientation = VERTICAL
        val color = android.widget.EditText(context).apply {
            hint = "#RRGGBB"
            setSingleLine()
            setText("#%06X".format(settings.keyColor and 0xffffff))
        }
        addView(color)
        fun choose(label: String, value: () -> Int) {
            addView(android.widget.Button(context).apply {
                text = label
                setOnClickListener {
                    try {
                        settings = settings.copy(keyColor = value())
                        color.setText("#%06X".format(settings.keyColor and 0xffffff))
                        changed(settings)
                    } catch (e: IllegalArgumentException) { color.error = "#RRGGBB" }
                }
            })
        }
        choose(context.getString(R.string.ui_green)) { Color.GREEN }
        choose(context.getString(R.string.ui_blue)) { Color.BLUE }
        choose(context.getString(R.string.ui_use_custom_color)) { Color.parseColor(color.text.toString()) }
        slider(context.getString(R.string.ui_layer_opacity), 100, (settings.opacity*100).toInt()) { settings.copy(opacity = it / 100f) }
        slider(context.getString(R.string.ui_key_sensitivity), 100, (settings.threshold*100).toInt()) { settings.copy(threshold = it / 100f) }
        slider(context.getString(R.string.ui_edge_softness), 100, (settings.softness*100).toInt()) { settings.copy(softness = (it / 100f).coerceAtLeast(0.001f)) }
        slider(context.getString(R.string.ui_chroma_scale), 200, (settings.scale*100).toInt()) { settings.copy(scale = (it / 100f).coerceAtLeast(0.05f)) }
        slider(context.getString(R.string.ui_horizontal_position), 200, (100+settings.x*100).toInt()) { settings.copy(x = (it - 100) / 100f) }
        slider(context.getString(R.string.ui_vertical_position), 200, (100+settings.y*100).toInt()) { settings.copy(y = (it - 100) / 100f) }
        slider(context.getString(R.string.ui_timing_offset_100_ms), 200, (100+settings.offsetMs/100).toInt()) { settings.copy(offsetMs = (it - 100) * 100L) }
    }
    private fun slider(name: String, maximum: Int, initial: Int, update: (Int) -> ChromaSettings) {
        val label = TextView(context).apply { text = "$name: $initial"; setTextColor(Color.WHITE) }
        addView(label)
        addView(SeekBar(context).apply {
            max = maximum
            progress = initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    label.text = "$name: $value"
                    settings = update(value)
                    changed(settings)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
    }
}
