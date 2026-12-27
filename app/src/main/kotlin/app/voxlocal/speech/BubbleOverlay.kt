package app.voxlocal.speech

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import app.voxlocal.R
import app.voxlocal.domain.screen.BubbleChrome

/**
 * A window that does not take focus, so the field and the keyboard stay up.
 * Touches outside the button pass through.
 */
internal class BubbleOverlay(
    context: Context,
    private val onStart: () -> Unit,
    private val onStop: () -> Unit,
    private val onCancel: () -> Unit,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val idleButton = idleButton(context)
    private val recordingRow = RecordingRow(context, onStop, onCancel)
    private var shown: View? = null
    private var shownCentered = false

    fun render(chrome: BubbleChrome) {
        if (windowManager == null) return
        if (!chrome.recording) {
            present(idleButton, centered = false)
            return
        }
        recordingRow.apply(chrome)
        present(recordingRow, centered = true)
    }

    fun hide() {
        val view = shown ?: return
        shown = null
        try {
            windowManager?.removeView(view)
        } catch (gone: IllegalArgumentException) {
            // The window is already gone.
        }
    }

    private fun present(view: View, centered: Boolean) {
        val manager = windowManager ?: return
        if (shown === view && shownCentered == centered) return
        val params = layoutParams(centered)
        if (shown === view) {
            shownCentered = centered
            try {
                manager.updateViewLayout(view, params)
            } catch (gone: IllegalArgumentException) {
                shown = null
            }
            return
        }
        hide()
        try {
            manager.addView(view, params)
            shown = view
            shownCentered = centered
        } catch (rejected: SecurityException) {
            shown = null
        } catch (rejected: WindowManager.BadTokenException) {
            shown = null
        }
    }

    private fun layoutParams(centered: Boolean): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = if (centered) {
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            } else {
                Gravity.BOTTOM or Gravity.END
            }
            x = if (centered) 0 else dp(20)
            y = dp(340)
        }
    }

    private fun idleButton(context: Context): ImageButton {
        return ImageButton(context, null, android.R.attr.borderlessButtonStyle).apply {
            setImageResource(R.drawable.ic_waveform)
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.bubble_glyph))
            background = circle(context.getColor(R.color.bubble_idle))
            contentDescription = context.getString(R.string.bubble_start)
            val size = dp(56)
            minimumWidth = size
            minimumHeight = size
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { onStart() }
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt().coerceAtLeast(1)

    private fun circle(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private inner class RecordingRow(
        context: Context,
        onStop: () -> Unit,
        onCancel: () -> Unit,
    ) : LinearLayout(context) {
        private val cancelButton = control(
            context,
            R.drawable.ic_bubble_close,
            R.color.bubble_glyph,
            R.color.bubble_idle,
            R.string.bubble_cancel,
            onCancel,
        )
        private val stopButton = control(
            context,
            R.drawable.ic_bubble_check,
            R.color.bubble_on_check,
            R.color.bubble_check,
            R.string.bubble_stop,
            onStop,
        )

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val dots = DotRow(context, context.getColor(R.color.bubble_glyph))
            addView(cancelButton, buttonParams())
            addView(dots, pillParams())
            addView(stopButton, buttonParams())
        }

        fun apply(chrome: BubbleChrome) {
            cancelButton.isEnabled = chrome.canCancel
            stopButton.isEnabled = chrome.canStop
            cancelButton.alpha = if (chrome.canCancel) 1f else 0.45f
            stopButton.alpha = if (chrome.canStop) 1f else 0.45f
        }

        private fun buttonParams(): LayoutParams {
            return LayoutParams(dp(56), dp(56)).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        }

        private fun pillParams(): LayoutParams {
            return LayoutParams(dp(120), dp(56)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }

        private fun control(
            context: Context,
            icon: Int,
            tint: Int,
            fill: Int,
            description: Int,
            click: () -> Unit,
        ): ImageButton {
            return ImageButton(context, null, android.R.attr.borderlessButtonStyle).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(context.getColor(tint))
                background = circle(context.getColor(fill))
                contentDescription = context.getString(description)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                setOnClickListener { click() }
            }
        }
    }
}

/** Five dots. One is darker, and the darker one steps across. */
private class DotRow(
    context: Context,
    private val color: Int,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lit = 0
    private val tick = object : Runnable {
        override fun run() {
            lit = (lit + 1) % DOTS
            invalidate()
            postDelayed(this, 180)
        }
    }

    init {
        contentDescription = context.getString(R.string.bubble_recording)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 1000f
            setColor(context.getColor(R.color.bubble_pill))
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tick)
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = height * 0.09f
        val step = width / (DOTS + 1f)
        val cy = height / 2f
        for (index in 0 until DOTS) {
            paint.color = color
            paint.alpha = if (index == lit) 255 else 80
            canvas.drawCircle(step * (index + 1), cy, radius, paint)
        }
    }

    private companion object {
        const val DOTS = 5
    }
}
