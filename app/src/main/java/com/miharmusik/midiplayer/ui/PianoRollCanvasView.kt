package com.miharmusik.midiplayer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class PianoRollCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var notesCount: Int = 0
    private var durationMs: Long = 1L
    private var playbackPositionMs: Long = 0L

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111827")
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        strokeWidth = 4f
    }

    fun setRollData(notes: List<*>, duration: Long) {
        notesCount = notes.size
        durationMs = duration.coerceAtLeast(1L)
        invalidate()
    }

    fun setPlaybackPositionMs(positionMs: Long) {
        playbackPositionMs = positionMs
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        if (notesCount <= 0) return
        val ratio = (playbackPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val x = ratio * width.toFloat()
        canvas.drawLine(x, 0f, x, height.toFloat(), cursorPaint)
    }
}
