package com.quran.chroma

import com.berrou94.quranchromastudio.R

import android.app.AlertDialog
import android.content.Context
import android.widget.*

data class OutputSettings(val height: Int = 0, val fps: Int = 0, val volume: Int = 100,
    val fromMs: Long = 0L, val toMs: Long = 0L)

fun showOutputSettings(context: Context, current: OutputSettings, bitrate: Int, duration: Long,
    save: (OutputSettings, Int) -> Unit) {
    val form = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(24,8,24,8) }
    fun label(s: String) { form.addView(TextView(context).apply { text=s }) }
    fun choices(title: String, values: List<String>, index: Int): Spinner {
        label(title)
        return Spinner(context).also { spinner ->
            spinner.adapter = ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,values)
            spinner.setSelection(index.coerceAtLeast(0)); form.addView(spinner)
        }
    }
    val heights=listOf(0,480,720,1080,2160); val rates=listOf(0,24,25,30,60); val bits=listOf(2,4,8,16,32)
    val height=choices(context.getString(R.string.ui_video_resolution),listOf(context.getString(R.string.ui_original),"480p","720p","1080p","2160p"),heights.indexOf(current.height))
    val fps=choices(context.getString(R.string.ui_frame_rate_limit),listOf(context.getString(R.string.ui_original_fps),"24","25","30","60"),rates.indexOf(current.fps))
    val bit=choices(context.getString(R.string.ui_bitrate_mbps),bits.map(Int::toString),bits.indexOf(bitrate/1000000))
    val volumes=listOf(0,25,50,75,100,125,150,200)
    val volume=choices(context.getString(R.string.ui_recitation_volume),volumes.map { "$it%" },volumes.indexOf(current.volume))
    fun field(title: String, ms: Long): EditText {
        label(title)
        return EditText(context).apply {
            inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            if(ms>0) setText((ms/1000.0).toString())
            form.addView(this)
        }
    }
    val from=field(context.getString(R.string.ui_trim_start_in_seconds),current.fromMs); val to=field(context.getString(R.string.ui_end_in_seconds_blank_for_full_length),current.toMs)
    val estimate=TextView(context); form.addView(estimate)
    fun seconds(input: EditText): Double? = input.text.toString().let { if(it.isBlank()) 0.0 else it.toDoubleOrNull() }
    fun size() {
        val end=seconds(to)?.takeIf { it>0 } ?: (duration/1000.0)
        val length=(end-(seconds(from) ?: 0.0)).coerceAtLeast(0.0)
        estimate.text=if(length>0) "الحجم التقريبي: %.1f MB".format(length*(bits[bit.selectedItemPosition]+.128)/8) else ""
    }
    bit.onItemSelectedListener=object : AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: AdapterView<*>?) {}
        override fun onItemSelected(parent: AdapterView<*>?,v: android.view.View?,position: Int,id: Long) { size() }
    }
    for(input in listOf(from,to)) input.addTextChangedListener(object : android.text.TextWatcher {
        override fun afterTextChanged(s: android.text.Editable?) { size() }
        override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int) {}
        override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int) {}
    })
    val dialog=AlertDialog.Builder(context).setTitle(context.getString(R.string.ui_export_options)).setView(ScrollView(context).apply { addView(form) })
        .setPositiveButton(context.getString(R.string.ui_save),null).setNegativeButton(context.getString(R.string.ui_cancel),null).create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val a=seconds(from); val b=seconds(to)
            if(a==null || b==null || !a.isFinite() || !b.isFinite() || a<0 || b<0 ||
                (b>0 && b<=a) || (duration>0 && (a*1000>=duration || b*1000>duration+1))) {
                to.error=context.getString(R.string.ui_check_start_and_end_times)
            } else {
                save(OutputSettings(heights[height.selectedItemPosition],rates[fps.selectedItemPosition],
                    volumes[volume.selectedItemPosition],(a*1000).toLong(),(b*1000).toLong()),bits[bit.selectedItemPosition]*1000000)
                dialog.dismiss()
            }
        }
    }
    dialog.show()
}
