package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import androidx.core.graphics.withClip
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders a Google Play Books-style 3D curved paper page-curl between two captured page bitmaps.
 * Supports L2R, R2L, and vertical page turns with dynamic grab-point tilt, mirrored translucent
 * back-of-page sheen, cylinder crest highlight, and dual ambient cast shadows.
 */
class PageCurlRenderer {
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backTintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    private val frontPath = Path()
    private val flapPath = Path()
    private val shadowPath = Path()
    private val flapMatrix = Matrix()

    private var frontBitmap: Bitmap? = null
    private var backBitmap: Bitmap? = null
    private var capturedFrontView: View? = null
    private var capturedBackView: View? = null

    fun clear() {
        capturedFrontView = null
        capturedBackView = null
        frontBitmap?.takeIf { !it.isRecycled }?.recycle()
        backBitmap?.takeIf { !it.isRecycled }?.recycle()
        frontBitmap = null
        backBitmap = null
    }

    fun captureIfNeeded(
        frontView: View?,
        backView: View?,
        width: Int,
        height: Int,
    ): Boolean {
        if (width <= 0 || height <= 0 || frontView == null || backView == null) return false
        if (capturedFrontView === frontView && frontBitmap != null && capturedBackView === backView && backBitmap != null) {
            return true
        }
        clear()
        val fBmp = snapshot(frontView, width, height) ?: return false
        val bBmp = snapshot(backView, width, height) ?: run {
            fBmp.recycle()
            return false
        }
        frontBitmap = fBmp
        backBitmap = bBmp
        capturedFrontView = frontView
        capturedBackView = backView
        return true
    }

    private fun snapshot(
        view: View,
        width: Int,
        height: Int,
    ): Bitmap? =
        try {
            // Render at full viewport resolution capped reasonably for 60/120fps memory headroom.
            val maxDim = 1600f
            val scale = min(1f, maxDim / max(width, height).toFloat())
            val bw = max(1, (width * scale).toInt())
            val bh = max(1, (height * scale).toInt())
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.scale(scale, scale)
            view.draw(c)
            bmp
        } catch (_: Throwable) {
            null
        }

    /**
     * Draws a horizontal curl frame onto [canvas].
     *
     * @param progress 0f (showing full front page) .. 1f (showing full back page).
     * @param curlFromRight true when peeling from the right edge toward the left (L2R forward / R2L backward).
     * @param touchYNorm normalized vertical touch/anchor point in [0f, 1f] to tilt the fold naturally.
     */
    fun drawHorizontalCurl(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        curlFromRight: Boolean,
        touchYNorm: Float,
        paperBackColor: Int,
    ) {
        val front = frontBitmap ?: return
        val back = backBitmap ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val p = progress.coerceIn(0f, 1f)
        val arch = sin(p * PI).toFloat()

        // Draw the revealed underlying page cleanly across the full viewport.
        canvas.drawBitmap(back, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)

        // Work in normalized coordinates where the curl always peels from right (w) -> left (0).
        canvas.save()
        if (!curlFromRight) {
            canvas.translate(w, 0f)
            canvas.scale(-1f, 1f)
        }

        val tilt = ((touchYNorm.coerceIn(0.08f, 0.92f)) - 0.5f) * w * 0.22f * arch
        val baseFoldX = w * (1f - p)
        val bow = w * 0.12f * arch
        val topX = (baseFoldX + tilt).coerceIn(-w * 0.25f, w + w * 0.08f)
        val botX = (baseFoldX - tilt).coerceIn(-w * 0.25f, w + w * 0.08f)
        val midX = (topX + botX) * 0.5f + bow
        val flapWidth = (w * 0.17f * arch + w * 0.015f).coerceAtMost(w * 0.26f)
        val shadowWidth = (w * 0.14f * arch).coerceAtLeast(1f)

        // 1. Cast drop shadow from the curled fold onto the revealed underlying page.
        shadowPath.reset()
        shadowPath.moveTo(topX, 0f)
        shadowPath.quadTo(midX, h * 0.5f, botX, h)
        shadowPath.lineTo(botX + shadowWidth, h)
        shadowPath.quadTo(midX + shadowWidth * 1.15f, h * 0.5f, topX + shadowWidth, 0f)
        shadowPath.close()

        val shadowAlpha = (128f * arch).toInt().coerceIn(0, 140)
        shadowPaint.shader =
            LinearGradient(
                baseFoldX,
                0f,
                baseFoldX + shadowWidth,
                0f,
                intArrayOf(
                    Color.argb(shadowAlpha, 0, 0, 0),
                    Color.argb((shadowAlpha * 0.38f).toInt(), 0, 0, 0),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawPath(shadowPath, shadowPaint)

        // 2. Front un-turned page clipped along the curved fold edge.
        frontPath.reset()
        frontPath.moveTo(0f, 0f)
        frontPath.lineTo(topX, 0f)
        frontPath.quadTo(midX, h * 0.5f, botX, h)
        frontPath.lineTo(0f, h)
        frontPath.close()

        canvas.withClip(frontPath) {
            if (!curlFromRight) {
                canvas.save()
                canvas.translate(w, 0f)
                canvas.scale(-1f, 1f)
                canvas.drawBitmap(front, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(front, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)
            }

            // Soft crease shadow inside the front page leading up to the fold crest.
            val innerShadowWidth = max(6f, w * 0.055f * arch)
            val innerAlpha = (72f * arch).toInt().coerceIn(0, 80)
            shadowPaint.shader =
                LinearGradient(
                    baseFoldX - innerShadowWidth,
                    0f,
                    baseFoldX + bow * 0.5f,
                    0f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(innerAlpha, 0, 0, 0),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w, h, shadowPaint)
        }

        // 3. Curled back-of-page paper flap with mirrored subtle bleed-through and cylinder sheen.
        val flapTopX = topX - flapWidth * 0.85f
        val flapBotX = botX - flapWidth * 0.85f
        val flapMidX = midX - flapWidth * 1.15f

        flapPath.reset()
        flapPath.moveTo(topX, 0f)
        flapPath.quadTo(midX, h * 0.5f, botX, h)
        flapPath.lineTo(flapBotX, h)
        flapPath.quadTo(flapMidX, h * 0.5f, flapTopX, 0f)
        flapPath.close()

        canvas.withClip(flapPath) {
            // Subtle mirrored bleed-through of the turning page onto the reverse side of the sheet.
            flapMatrix.reset()
            val scaleX = w / front.width.toFloat()
            val scaleY = h / front.height.toFloat()
            flapMatrix.setScale(-scaleX, scaleY)
            flapMatrix.postTranslate(baseFoldX * 2f + bow * 0.35f, 0f)
            bitmapPaint.alpha = 52
            canvas.drawBitmap(front, flapMatrix, bitmapPaint)
            bitmapPaint.alpha = 255

            // Paper tint overlay matching the reader background.
            val tintR = Color.red(paperBackColor)
            val tintG = Color.green(paperBackColor)
            val tintB = Color.blue(paperBackColor)
            backTintPaint.color = Color.argb(215, tintR, tintG, tintB)
            canvas.drawRect(0f, 0f, w, h, backTintPaint)

            // 3D cylindrical specular highlight crest + folded edge shading.
            val creaseLeft = baseFoldX - flapWidth
            val creaseRight = baseFoldX + bow * 0.65f
            sheenPaint.shader =
                LinearGradient(
                    creaseLeft,
                    0f,
                    creaseRight,
                    0f,
                    intArrayOf(
                        Color.argb((95f * arch).toInt(), 0, 0, 0),
                        Color.argb((115f * arch).toInt(), 255, 255, 255),
                        Color.argb((42f * arch).toInt(), 255, 255, 255),
                        Color.argb((85f * arch).toInt(), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.38f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w, h, sheenPaint)
        }

        // Crisp subtle rim stroke along the outer edge of the curled sheet.
        edgePaint.strokeWidth = max(1f, w * 0.0025f)
        edgePaint.color = Color.argb((75f * arch).toInt(), 255, 255, 255)
        canvas.drawPath(flapPath, edgePaint)

        canvas.restore()
    }

    /**
     * Draws a vertical curl frame onto [canvas] for [VerticalPagerViewer].
     */
    fun drawVerticalCurl(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        curlFromBottom: Boolean,
        touchXNorm: Float,
        paperBackColor: Int,
    ) {
        val front = frontBitmap ?: return
        val back = backBitmap ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val p = progress.coerceIn(0f, 1f)
        val arch = sin(p * PI).toFloat()

        canvas.drawBitmap(back, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)

        canvas.save()
        if (!curlFromBottom) {
            canvas.translate(0f, h)
            canvas.scale(1f, -1f)
        }

        val tilt = ((touchXNorm.coerceIn(0.08f, 0.92f)) - 0.5f) * h * 0.18f * arch
        val baseFoldY = h * (1f - p)
        val bow = h * 0.10f * arch
        val leftY = (baseFoldY + tilt).coerceIn(-h * 0.2f, h + h * 0.08f)
        val rightY = (baseFoldY - tilt).coerceIn(-h * 0.2f, h + h * 0.08f)
        val midY = (leftY + rightY) * 0.5f + bow
        val flapHeight = (h * 0.15f * arch + h * 0.015f).coerceAtMost(h * 0.24f)
        val shadowHeight = (h * 0.12f * arch).coerceAtLeast(1f)

        shadowPath.reset()
        shadowPath.moveTo(0f, leftY)
        shadowPath.quadTo(w * 0.5f, midY, w, rightY)
        shadowPath.lineTo(w, rightY + shadowHeight)
        shadowPath.quadTo(w * 0.5f, midY + shadowHeight * 1.15f, 0f, leftY + shadowHeight)
        shadowPath.close()

        val shadowAlpha = (120f * arch).toInt().coerceIn(0, 130)
        shadowPaint.shader =
            LinearGradient(
                0f,
                baseFoldY,
                0f,
                baseFoldY + shadowHeight,
                intArrayOf(
                    Color.argb(shadowAlpha, 0, 0, 0),
                    Color.argb((shadowAlpha * 0.35f).toInt(), 0, 0, 0),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawPath(shadowPath, shadowPaint)

        frontPath.reset()
        frontPath.moveTo(0f, 0f)
        frontPath.lineTo(w, 0f)
        frontPath.lineTo(w, rightY)
        frontPath.quadTo(w * 0.5f, midY, 0f, leftY)
        frontPath.close()

        canvas.withClip(frontPath) {
            if (!curlFromBottom) {
                canvas.save()
                canvas.translate(0f, h)
                canvas.scale(1f, -1f)
                canvas.drawBitmap(front, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(front, null, android.graphics.RectF(0f, 0f, w, h), bitmapPaint)
            }
        }

        val flapLeftY = leftY - flapHeight * 0.85f
        val flapRightY = rightY - flapHeight * 0.85f
        val flapMidY = midY - flapHeight * 1.15f
        flapPath.reset()
        flapPath.moveTo(0f, leftY)
        flapPath.quadTo(w * 0.5f, midY, w, rightY)
        flapPath.lineTo(w, flapRightY)
        flapPath.quadTo(w * 0.5f, flapMidY, 0f, flapLeftY)
        flapPath.close()

        canvas.withClip(flapPath) {
            backTintPaint.color = Color.argb(225, Color.red(paperBackColor), Color.green(paperBackColor), Color.blue(paperBackColor))
            canvas.drawRect(0f, 0f, w, h, backTintPaint)
            sheenPaint.shader =
                LinearGradient(
                    0f,
                    baseFoldY - flapHeight,
                    0f,
                    baseFoldY + bow * 0.65f,
                    intArrayOf(
                        Color.argb((90f * arch).toInt(), 0, 0, 0),
                        Color.argb((110f * arch).toInt(), 255, 255, 255),
                        Color.argb((75f * arch).toInt(), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w, h, sheenPaint)
        }

        canvas.restore()
    }
}
