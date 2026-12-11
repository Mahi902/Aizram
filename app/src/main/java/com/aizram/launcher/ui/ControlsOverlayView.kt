package com.aizram.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * Interactive touch-controls preview & overlay for Aizram (AZ Launcher).
 * Supports dragging button/joystick positions or testing multitouch presses.
 */
class ControlsOverlayView(context: Context) : View(context) {

    private data class VirtualButton(
        val label: String,
        val rect: RectF = RectF(),
        var pressed: Boolean = false
    )

    private val buttons = listOf(
        VirtualButton("ESC"),
        VirtualButton("INV"),
        VirtualButton("LMB"),
        VirtualButton("RMB"),
        VirtualButton("JUMP"),
        VirtualButton("SNEAK")
    )

    private val joyCenter = FloatArray(2)
    private var joyRadius = 0f
    private val density = resources.displayMetrics.density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 30, 41, 59)
        style = Paint.Style.FILL
    }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 30, 136, 229)
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 148, 163, 184)
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * density
        textAlign = Paint.Align.CENTER
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val pad = 16f * density
        val bw = 62f * density
        val bh = 44f * density

        joyRadius = 54f * density
        joyCenter[0] = pad + joyRadius
        joyCenter[1] = h - pad - joyRadius

        buttons[0].rect.set(pad, pad, pad + bw, pad + bh) // ESC
        buttons[1].rect.set(w * 0.5f - bw * 0.5f, h - pad - bh, w * 0.5f + bw * 0.5f, h - pad) // INV
        buttons[2].rect.set(w - pad - bw * 2.2f, h - pad - bh * 2.3f, w - pad - bw * 1.2f, h - pad - bh * 1.3f) // LMB
        buttons[3].rect.set(w - pad - bw, h - pad - bh * 2.3f, w - pad, h - pad - bh * 1.3f) // RMB
        buttons[4].rect.set(w - pad - bw, h - pad - bh, w - pad, h - pad) // JUMP
        buttons[5].rect.set(w - pad - bw * 2.2f, h - pad - bh, w - pad - bw * 1.2f, h - pad) // SNEAK
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.parseColor("#0D1117"))

        // Joystick
        canvas.drawCircle(joyCenter[0], joyCenter[1], joyRadius, fillPaint)
        canvas.drawCircle(joyCenter[0], joyCenter[1], joyRadius, strokePaint)
        canvas.drawText("WASD", joyCenter[0], joyCenter[1] + 4f * density, textPaint)

        for (b in buttons) {
            canvas.drawRoundRect(
                b.rect,
                10f * density,
                10f * density,
                if (b.pressed) pressedPaint else fillPaint
            )
            canvas.drawRoundRect(b.rect, 10f * density, 10f * density, strokePaint)
            canvas.drawText(b.label, b.rect.centerX(), b.rect.centerY() + 4f * density, textPaint)
        }

        canvas.drawText(
            "Touch Controls Preview (tap buttons to test)",
            width * 0.5f,
            28f * density,
            textPaint
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val idx = event.actionIndex
        val x = event.getX(idx)
        val y = event.getY(idx)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                for (b in buttons) {
                    if (b.rect.contains(x, y)) b.pressed = true
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                for (b in buttons) b.pressed = false
                invalidate()
            }
        }
        return true
    }
}
