package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter as AndroidColorFilter
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import java.io.File
import kotlin.math.roundToInt

object AnimatedImageCompat {

    fun decodeGifDrawable(
        context: Context,
        file: File? = null,
        uri: Uri? = null,
        maxWidth: Int = 2400,
        maxHeight: Int = 3200
    ): Drawable? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return runCatching {
                val source = when {
                    file != null -> ImageDecoder.createSource(file)
                    uri != null -> ImageDecoder.createSource(context.contentResolver, uri)
                    else -> return null
                }
                val drawable = ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxWidth || h > maxHeight) {
                        val ratio = minOf(maxWidth.toFloat() / w, maxHeight.toFloat() / h)
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(1),
                            (h * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
                if (drawable is AnimatedImageDrawable) {
                    drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                }
                drawable
            }.getOrNull()
        }

        @Suppress("DEPRECATION")
        val movie: Movie? = runCatching {
            when {
                file != null -> Movie.decodeFile(file.absolutePath)
                uri != null -> context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
                else -> null
            }
        }.getOrNull()

        if (movie != null && movie.width() > 0 && movie.height() > 0) {
            return MovieCompatDrawable(movie)
        }
        return null
    }
}

@Suppress("DEPRECATION")
private class MovieCompatDrawable(
    private val movie: Movie
) : Drawable(), Animatable {

    private var isAnimating = false
    private var startTimeMs = 0L
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val frameRunnable = Runnable {
        if (isAnimating) {
            invalidateSelf()
            scheduleSelf(this.frameRunnableRef, SystemClock.uptimeMillis() + 33L)
        }
    }
    private val frameRunnableRef: Runnable = frameRunnable

    override fun getIntrinsicWidth(): Int = movie.width()

    override fun getIntrinsicHeight(): Int = movie.height()

    override fun draw(canvas: Canvas) {
        val duration = movie.duration().let { if (it <= 0) 1000 else it }
        val now = SystemClock.uptimeMillis()
        if (startTimeMs == 0L) startTimeMs = now
        val relTime = if (isAnimating) {
            ((now - startTimeMs) % duration).toInt()
        } else {
            0
        }
        movie.setTime(relTime)

        val mw = movie.width().coerceAtLeast(1)
        val mh = movie.height().coerceAtLeast(1)
        val b = bounds
        val bw = b.width().coerceAtLeast(1)
        val bh = b.height().coerceAtLeast(1)

        val needsLayer = paint.colorFilter != null || paint.alpha < 255
        val saveCount = if (needsLayer) {
            canvas.saveLayer(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), paint)
        } else {
            canvas.save()
        }
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(bw.toFloat() / mw.toFloat(), bh.toFloat() / mh.toFloat())
        movie.draw(canvas, 0f, 0f)
        canvas.restoreToCount(saveCount)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: AndroidColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun start() {
        if (isAnimating) return
        isAnimating = true
        startTimeMs = SystemClock.uptimeMillis()
        invalidateSelf()
        scheduleSelf(frameRunnable, SystemClock.uptimeMillis() + 33L)
    }

    override fun stop() {
        if (!isAnimating) return
        isAnimating = false
        unscheduleSelf(frameRunnable)
    }

    override fun isRunning(): Boolean = isAnimating
}

class AnimatedDrawablePainter(
    private val drawable: Drawable,
    private val fallbackWidth: Int = 0,
    private val fallbackHeight: Int = 0
) : Painter(), RememberObserver {

    private var drawInvalidateTick by mutableIntStateOf(0)
    private var drawableIntrinsicSize by mutableStateOf(computeSize())
    private val mainHandler = Handler(Looper.getMainLooper())

    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            drawInvalidateTick++
            drawableIntrinsicSize = computeSize()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            mainHandler.postAtTime(what, who, `when`)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            mainHandler.removeCallbacks(what, who)
        }
    }

    private fun computeSize(): Size {
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: fallbackWidth
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: fallbackHeight
        return if (w > 0 && h > 0) Size(w.toFloat(), h.toFloat()) else Size.Unspecified
    }

    override val intrinsicSize: Size
        get() = drawableIntrinsicSize

    override fun applyAlpha(alpha: Float): Boolean {
        drawable.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean {
        drawable.colorFilter = colorFilter?.asAndroidColorFilter()
        return true
    }

    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            // Read tick state in draw phase so frame updates skip recomposition
            drawInvalidateTick
            drawable.setBounds(
                0,
                0,
                size.width.roundToInt().coerceAtLeast(1),
                size.height.roundToInt().coerceAtLeast(1)
            )
            canvas.save()
            drawable.draw(canvas.nativeCanvas)
            canvas.restore()
        }
    }

    override fun onRemembered() {
        drawable.callback = callback
        drawable.setVisible(true, true)
        (drawable as? Animatable)?.start()
    }

    override fun onForgotten() {
        (drawable as? Animatable)?.stop()
        drawable.setVisible(false, false)
        drawable.callback = null
        mainHandler.removeCallbacksAndMessages(drawable)
    }

    override fun onAbandoned() {
        onForgotten()
    }
}
