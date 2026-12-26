package app.nightsky.look

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.min

internal const val BREATHE_MS = 60_000L
private const val CYCLE_MS = 10_000L
private const val IN_MS = 4_000L

internal data class Breath(val inhale: Boolean, val size: Float, val secondsLeft: Int)

/** Four seconds in, six out, as in the preview. [size] is 0 (empty) to 1 (full). */
internal fun breathAt(elapsedMs: Long): Breath {
    val e = elapsedMs.coerceAtLeast(0) % CYCLE_MS
    val inhale = e < IN_MS
    val linear = if (inhale) e / IN_MS.toFloat() else 1 - (e - IN_MS) / (CYCLE_MS - IN_MS).toFloat()
    val left = ceil((BREATHE_MS - elapsedMs).coerceAtLeast(0) / 1000.0).toInt()
    return Breath(inhale, linear * linear * (3 - 2 * linear), left)
}

/** One minute of slow breathing. */
class BreatheActivity : Activity() {
    private var start = 0L
    private lateinit var circle: CircleView
    private lateinit var phase: TextView
    private lateinit var seconds: TextView
    private lateinit var done: Button
    private val tick = Runnable { step() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        start = savedInstanceState?.getLong(KEY) ?: SystemClock.elapsedRealtime()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        circle = CircleView(this)
        phase = text(32f, Look.fontTitle(this), Color.WHITE).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        seconds = text(18f, Look.fontText(this), 0xFFB8B8B8.toInt())
        done = Button(this).apply {
            setText(R.string.look_close)
            typeface = Look.fontText(context)
            setOnClickListener { finish() }
        }
        val dp = resources.displayMetrics.density
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = (24 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            addView(circle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(phase)
            addView(seconds)
            addView(done, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (56 * dp).toInt()))
        }
        // The outer frame takes the system bar padding, so the button never sits under the navigation bar.
        setContentView(
            FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                fitsSystemWindows = true
                addView(column)
            },
        )
    }

    private fun text(sp: Float, font: android.graphics.Typeface, color: Int) = TextView(this).apply {
        textSize = sp
        typeface = font
        setTextColor(color)
        gravity = Gravity.CENTER
    }

    override fun onResume() {
        super.onResume()
        step()
    }

    override fun onPause() {
        circle.removeCallbacks(tick)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY, start)
    }

    private fun step() {
        circle.removeCallbacks(tick)
        val elapsed = SystemClock.elapsedRealtime() - start
        val finished = elapsed >= BREATHE_MS
        val now = breathAt(min(elapsed, BREATHE_MS))
        circle.breath = if (finished) .5f else now.size
        circle.invalidate()
        val words = getString(
            if (finished) R.string.look_well_done else if (now.inhale) R.string.look_breathe_in else R.string.look_breathe_out,
        )
        // Only on a change, so a screen reader says each phase once.
        if (phase.text.toString() != words) phase.text = words
        seconds.text = if (finished) "" else getString(R.string.look_seconds, now.secondsLeft)
        if (finished) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else circle.postDelayed(tick, 50)
    }

    private class CircleView(context: Context) : View(context) {
        var breath = 0f
        override fun onDraw(canvas: Canvas) {
            val size = min(width, height).toFloat()
            WidgetArt.breathDots(canvas, size, (width - size) / 2, (height - size) / 2, breath)
        }
    }

    private companion object {
        const val KEY = "start"
    }
}
