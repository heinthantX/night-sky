package app.nightsky.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.util.Log
import app.nightsky.core.Mood
import app.nightsky.core.Picture
import app.nightsky.core.Scene
import java.time.LocalTime
import kotlin.math.pow

/** A finger on the picture: where, and how many seconds ago. */
data class Tap(val x: Float, val y: Float, val seconds: Float)

/** Everything that changes a picture from one frame to the next. */
data class Frame(
    val picture: Picture, val seconds: Float, val breath: Float = .3f, val moods: List<Mood> = emptyList(),
    val glow: Int = 100, val zoom: Float = 1f, val tap: Tap? = null,
    /** Share of the real size that is computed; it is scaled up afterwards. */
    val scale: Float = .5f,
    /** How high the breath stands over the picture: 0 is the bottom, 1 the top; null without the wave. */
    val water: Float? = null,
) {
    constructor(scene: Scene, seconds: Float, moods: List<Mood> = emptyList()) : this(Picture(scene), seconds, moods = moods)
}

/**
 * The wallpaper pictures, drawn by the graphics chip from assets/sky. A picture is kept until its
 * [Frame] changes, so a still one costs nothing. One instance serves one place on the screen.
 */
class SkyArt(context: Context) {
    private val app = context.applicationContext
    private val node = RenderNode("sky").apply { setUseCompositingLayer(true, null) }
    private val paint = Paint()
    private var shader: RuntimeShader? = null
    private var loaded: Picture? = null
    private var photo: Bitmap? = null
    private var drawn: Any? = null

    fun draw(c: Canvas, w: Float, h: Float, f: Frame) {
        if (w <= 0f || h <= 0f) return
        val s = if (c.isHardwareAccelerated) shader(f.picture, w.toInt()) else null
        // Without the shader the older dot drawing stands in, so the screen is never empty.
        if (s == null) return DotArt.draw(c, w, h, f.picture.scene ?: Scene.STARS, f.seconds, f.breath, f.moods, f.glow, zoom = f.zoom)
        // A photo costs little and loses its detail at half the size.
        val scale = if (photo != null) 1f else f.scale
        val pw = (w * scale).toInt().coerceAtLeast(1)
        val ph = (h * scale).toInt().coerceAtLeast(1)
        // The hills follow the time of day, also in a still picture.
        val now = LocalTime.now()
        val key = listOf(f, pw, ph, if (f.picture.scene == Scene.PAPER) now.toSecondOfDay() / 60 else 0)
        if (key != drawn || !node.hasDisplayList()) {
            set(s, f, pw.toFloat(), ph.toFloat(), now)
            paint.shader = s
            node.setPosition(0, 0, pw, ph)
            val into = node.beginRecording(pw, ph)
            into.drawRect(0f, 0f, pw.toFloat(), ph.toFloat(), paint)
            node.endRecording()
            drawn = key
        }
        c.save()
        c.scale(w / pw, h / ph)
        c.drawRenderNode(node)
        c.restore()
    }

    private fun shader(picture: Picture, w: Int): RuntimeShader? {
        if (loaded == picture) return shader
        loaded = picture
        drawn = null
        shader = runCatching {
            photo = if (picture.scene == null) OwnPictures.read(app, picture, w) ?: error("its file is gone") else null
            RuntimeShader(text("common") + text(file(picture)) + text("end")).also { s ->
                photo?.let {
                    s.setInputShader("P", BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
                    s.setFloatUniform("S", it.width.toFloat(), it.height.toFloat())
                }
            }
        }.onFailure { Log.w("NightSky", "picture ${picture.key} cannot be drawn", it) }.getOrNull()
        return shader
    }

    private fun text(name: String) = app.assets.open("sky/$name.agsl").bufferedReader().use { it.readText() }

    private fun set(s: RuntimeShader, f: Frame, w: Float, h: Float, now: LocalTime) {
        val values = mapOf(
            "R" to floatArrayOf(w, h), "T" to floatArrayOf(f.seconds), "B" to floatArrayOf(f.breath), "Z" to floatArrayOf(f.zoom),
            "G" to floatArrayOf(gain(f.glow)), "K" to floatArrayOf(f.moods.size.toFloat()), "H" to floatArrayOf(hour(now)),
            "M" to touch(f.tap, w / h, f.zoom), "Q" to moods(f.moods), "W" to floatArrayOf(f.water ?: 0f, if (f.water == null) 0f else 1f),
        )
        for ((name, v) in values) s.setFloatUniform(name, v)
    }

    companion object {
        /** The moment that shows each picture at its best, for still ones. */
        const val STILL_SECONDS = 21f
        private const val LONG_AGO = 99f

        internal fun file(p: Picture) = p.scene?.let { (if (it.dots) "dot_" else "") + it.name.lowercase() } ?: "own"

        /** One frame as a picture that can be saved or handed to the system; null when the graphics chip refuses. */
        fun still(context: Context, w: Int, h: Int, f: Frame): Bitmap? = runCatching {
            val root = RenderNode("still").apply { setPosition(0, 0, w, h) }
            SkyArt(context).draw(root.beginRecording(w, h), w.toFloat(), h.toFloat(), f.copy(scale = 1f))
            root.endRecording()
            val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
            ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, usage).use { reader ->
                val renderer = HardwareRenderer()
                try {
                    renderer.setSurface(reader.surface)
                    renderer.setContentRoot(root)
                    renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                    reader.acquireNextImage().use { image ->
                        image.hardwareBuffer!!.use { Bitmap.wrapHardwareBuffer(it, ColorSpace.get(ColorSpace.Named.SRGB))!!.copy(Bitmap.Config.ARGB_8888, false) }
                    }
                } finally {
                    renderer.destroy()
                }
            }
        }.onFailure { Log.w("NightSky", "no still picture", it) }.getOrNull()

        /** Brightness of the picture for the 10 to 100 of the setting; the middle still shows it well. */
        internal fun gain(glow: Int) = (glow.coerceIn(0, 100) / 100f).pow(.35f)

        /** Where the wave stands for a breath from 0, empty, to 1, full. */
        fun level(full: Float) = .14f + .66f * full.coerceIn(0f, 1f)

        /** Midnight is 0, noon .5. */
        internal fun hour(t: LocalTime) = t.toSecondOfDay() / 86_400f

        /** Where the tap is in the picture: the middle is 0, up is positive, the width is 1. [tap] has x and y from 0 to 1. */
        internal fun touch(tap: Tap?, ratio: Float, zoom: Float) =
            if (tap == null) floatArrayOf(0f, 0f, LONG_AGO) else floatArrayOf((tap.x - .5f) / zoom, (.5f - tap.y) / ratio / zoom, tap.seconds)

        /** The twelve stars: 0 is not lit yet, red is a heavy day. */
        internal fun moods(moods: List<Mood>) = FloatArray(12) { i ->
            when (moods.getOrNull(i)) { null -> 0f; Mood.CALM -> 1f; Mood.SOSO -> .6f; Mood.HEAVY -> -.9f }
        }
    }
}

/** Keeps the moving wallpaper light: first fewer computed points, then fewer frames when the phone cannot keep up. */
internal class Pace {
    var scale = .5f
        private set
    var frameMs = 42L // 24 frames a second
        private set
    private var frames = 0
    private var spent = 0L

    fun reset() { scale = .5f; frameMs = 42L; frames = 0; spent = 0 }

    /** Tells how long one frame took. Judged over a second and a half, so one slow moment changes nothing. */
    fun took(ms: Long) {
        spent += ms
        if (++frames < 36) return
        val slow = spent / frames > 30
        frames = 0
        spent = 0
        if (slow) if (scale > .4f) scale = .36f else frameMs = 83L
    }
}
