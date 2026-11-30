package com.berrou94.quranchromastudio

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.quran.chroma.MainActivity as EditorActivity
import com.quran.chroma.VerseCreatorActivity

class MainActivity : AppCompatActivity() {
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        column.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }, dp(80), dp(80))
        column.addView(TextView(this).apply {
            setText(R.string.ui_quran_chroma_studio)
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(getColor(R.color.gold_secondary))
            setPadding(0, dp(10), 0, dp(16))
        })
        fun card(title: Int, description: Int, action: Int, open: () -> Unit) {
            val card = MaterialCardView(this).apply {
                radius = dp(16).toFloat()
                cardElevation = dp(3).toFloat()
                strokeWidth = dp(1)
                strokeColor = getColor(R.color.emerald_primary)
                setCardBackgroundColor(getColor(R.color.surface_dark))
            }
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20),dp(16),dp(20),dp(16))
            }
            body.addView(TextView(this).apply { setText(title); textSize=22f; setTextColor(getColor(R.color.text_primary)) })
            body.addView(TextView(this).apply {
                setText(description); textSize=16f; setTextColor(getColor(R.color.text_secondary))
                setPadding(0,dp(6),0,dp(12))
            })
            body.addView(MaterialButton(this).apply {
                setText(action); setTextColor(getColor(R.color.background_dark))
                setBackgroundColor(getColor(R.color.gold_secondary)); cornerRadius=dp(10)
                setOnClickListener { open() }
            })
            card.addView(body)
            column.addView(card, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(14) })
        }
        card(R.string.ui_verse_creator,R.string.creator_description,R.string.open_creator) {
            startActivityForResult(Intent(this,VerseCreatorActivity::class.java),1)
        }
        card(R.string.video_editor,R.string.editor_description,R.string.open_editor) {
            startActivity(Intent(this,EditorActivity::class.java))
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==1 && resultCode==RESULT_OK) data?.getStringExtra("verseFile")?.let {
            startActivity(Intent(this,EditorActivity::class.java).putExtra("verseFile",it))
        }
    }
}
