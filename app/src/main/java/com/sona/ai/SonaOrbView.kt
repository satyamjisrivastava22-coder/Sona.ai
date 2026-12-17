package com.sona.ai

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class SonaOrbView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class State { IDLE, LISTENING, THINKING, SPEAKING }

    private var state: State = State.IDLE
    private var phase: Float = 0f

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setOrbState(newState: State) {
        state = newState
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = (minOf(width, height) * 0.24f)

        val speed = when (state) {
            State.IDLE -> 0.03f
            State.LISTENING -> 0.09f
            State.THINKING -> 0.14f
            State.SPEAKING -> 0.18f
        }
        phase += speed

        val pulse = when (state) {
            State.IDLE -> sin(phase) * 10f
            State.LISTENING -> sin(phase * 1.6f) * 20f
            State.THINKING -> sin(phase * 2.2f) * 14f
            State.SPEAKING -> (sin(phase * 3f) * 26f)
        }

        val r = baseRadius + pulse

        val glowColor = when (state) {
            State.IDLE -> Color.argb(120, 255, 20, 60)
            State.LISTENING -> Color.argb(165, 255, 60, 120)
            State.THINKING -> Color.argb(160, 180, 40, 255)
            State.SPEAKING -> Color.argb(200, 255, 0, 55)
        }
        glowPaint.shader = RadialGradient(
            cx, cy, r * 1.9f,
            intArrayOf(glowColor, Color.TRANSPARENT),
            floatArrayOf(0.25f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.9f, glowPaint)

        ringPaint.color = Color.argb(190, 255, 45, 85)
        for (i in 0..2) {
            val ringR = r * (1.22f + i * 0.18f)
            val startAngle = (phase * 40f * (if (i % 2 == 0) 1 else -1)) + i * 60f
            val rect = RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
            canvas.drawArc(rect, startAngle, 110f, false, ringPaint)
            canvas.drawArc(rect, startAngle + 180f, 70f, false, ringPaint)
        }

        corePaint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.25f, r,
            intArrayOf(Color.rgb(255, 190, 200), Color.rgb(235, 10, 55), Color.rgb(70, 0, 18)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, corePaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 120, 150) }
        for (j in 0..7) {
            val angle = phase * 0.8f + j * (Math.PI.toFloat() / 4f)
            val px = cx + cos(angle) * (r * 1.48f)
            val py = cy + sin(angle) * (r * 1.48f)
            canvas.drawCircle(px, py, 5f, dotPaint)
        }

        postInvalidateOnAnimation()
    }
}
