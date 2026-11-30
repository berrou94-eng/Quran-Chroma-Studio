package com.quran.chroma

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToLong

/** Window onto the project clock. Drag the ruler to seek, a clip edge to trim, or its body to move. */
class TimelineView(context: Context, private val timeline: VerseTimeline,
    private val clock: () -> Long, private val duration: () -> Long, private val seek: (Long) -> Unit,
    private val onEdit: () -> Unit) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var windowMs = 30000L
    private var origin = 0L
    private var down = 0L
    private var editing: VerseClip? = null
    private var draft: VerseClip? = null
    private var handle = 0
    private val length get() = maxOf(1000L, duration(),timeline.snapshot().maxOfOrNull { it.endMs } ?: 0L)
    private val span get() = minOf(length,windowMs)
    private fun x(time: Long) = (time-origin).toFloat() / span * width
    private fun time(x: Float) = (origin + (x / width * span).roundToLong()).coerceIn(0,length)
    fun zoom(factor: Float) {
        windowMs = (span * factor).roundToLong().coerceIn(1000L, maxOf(length,1000L))
        centerOn(clock()); invalidate()
    }
    private fun centerOn(time: Long) { origin = (time-span/2).coerceIn(0L,length-span) }
    override fun onDraw(canvas: Canvas) {
        if (editing == null && (clock() < origin || clock() > origin+span)) centerOn(clock())
        canvas.drawColor(Color.rgb(22,38,33))
        brush.color = Color.WHITE; brush.textSize = 12*density
        canvas.drawText("%.1f s".format(origin/1000.0),4*density,16*density,brush)
        val end = "%.1f s".format((origin+span)/1000.0)
        canvas.drawText(end,width-brush.measureText(end)-4*density,16*density,brush)
        for ((i,original) in timeline.snapshot().withIndex()) {
            val clip = if (original === editing) draft ?: original else original
            val left=x(clip.startMs); val right=x(clip.endMs)
            brush.color=if (original === editing) Color.rgb(176,143,70) else Color.rgb(32,123,96)
            canvas.drawRoundRect(left,24*density,right-1,height-4*density,5*density,5*density,brush)
            if(right-left>25*density) { brush.color=Color.WHITE; canvas.drawText((i+1).toString(),left+6*density,height-12*density,brush) }
        }
        brush.color=Color.rgb(234,201,125); brush.strokeWidth=2*density
        canvas.drawLine(x(clock()),0f,x(clock()),height.toFloat(),brush)
        postInvalidateDelayed(100)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val t=time(event.x)
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                down=t
                editing=if(event.y>=24*density) timeline.activeAt(t) else null
                val clip=editing
                handle=when {
                    clip==null -> 0
                    event.x-x(clip.startMs)<minOf(14*density,(x(clip.endMs)-x(clip.startMs))/3) -> -1
                    x(clip.endMs)-event.x<minOf(14*density,(x(clip.endMs)-x(clip.startMs))/3) -> 1
                    else -> 0
                }
                draft=clip
                if(clip==null) seek(t)
            }
            MotionEvent.ACTION_MOVE -> {
                val clip=editing
                if(clip==null) seek(t) else {
                    val delta=t-down
                    draft=when(handle) {
                        -1 -> clip.copy(startMs=(clip.startMs+delta).coerceIn(0,clip.endMs-1))
                        1 -> clip.copy(endMs=(clip.endMs+delta).coerceIn(clip.startMs+1,length))
                        else -> {
                            val start=(clip.startMs+delta).coerceIn(0,length-(clip.endMs-clip.startMs))
                            clip.copy(startMs=start,endMs=start+clip.endMs-clip.startMs)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
                val old=editing; val updated=draft
                if(event.actionMasked==MotionEvent.ACTION_UP && old!=null && updated!=null && old!=updated) {
                    timeline.replace(old,updated); onEdit()
                }
                editing=null; draft=null; parent.requestDisallowInterceptTouchEvent(false)
                performClick()
            }
        }
        invalidate(); return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
