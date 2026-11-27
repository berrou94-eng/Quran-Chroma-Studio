package com.quran.chroma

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
    val offsetMs: Long = 0L
)

class ChromaSettingsView(context: Context, private val changed: (ChromaSettings) -> Unit) : LinearLayout(context) {
    var settings = ChromaSettings()
        private set
    init {
        orientation = VERTICAL
        slider("حد إزالة الأخضر", 100, 18) { settings.copy(threshold = it / 100f) }
        slider("نعومة الحواف", 100, 12) { settings.copy(softness = (it / 100f).coerceAtLeast(0.001f)) }
        slider("حجم الكروما", 200, 100) { settings.copy(scale = (it / 100f).coerceAtLeast(0.05f)) }
        slider("الموضع الأفقي", 200, 100) { settings.copy(x = (it - 100) / 100f) }
        slider("الموضع العمودي", 200, 100) { settings.copy(y = (it - 100) / 100f) }
        slider("إزاحة التوقيت (100 مللي ثانية)", 200, 100) { settings.copy(offsetMs = (it - 100) * 100L) }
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
