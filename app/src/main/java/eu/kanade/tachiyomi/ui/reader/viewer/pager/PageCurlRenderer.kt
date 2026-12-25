package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import androidx.core.graphics.withClip
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Zero-copy, hardware-accelerated Google Play Books-style 3D curved paper page-curl renderer.
 *
 * Unlike software bitmap snapshotting (which fails silently on `SubsamplingScaleImageView`
 * hardware-backed GPU tiles), this renderer draws the live child views directly onto the
 * screen's hardware Canvas via [drawPage] clipped along curved quadratic Bezier fold paths,
 * complete with dual ambient shadows, mirrored back-of-page bleed-through, paper tint,
 * cylindrical specular crest highlight, and a crisp outer sheet rim.
 */
class PageCurlRenderer {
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

    /**
     * Draws a horizontal Google Play Books page-curl frame onto [canvas].
     *
     * Assumes [canvas] is already translated so `(0, 0)` is the top-left corner of the viewport.
     */
    fun drawHorizontalCurl(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        curlFromRight: Boolean,
        touchYNorm: Float,
        paperBackColor: Int,
        frontView: View,
        backView: View,
        drawPage: (Canvas, View) -> Unit,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val p = progress.coerceIn(0f, 1f)
        val arch = sin(p * PI).toFloat()

        // 1. Draw the revealed underlying page flat at full native resolution.
        drawPage(canvas, backView)

        // Work in normalized coordinates where the curl always peels from right (w) -> left (0).
        canvas.save()
        if (!curlFromRight) {
            canvas.translate(w, 0f)
            canvas.scale(-1f, 1f)
        }

        val tilt = ((touchYNorm.coerceIn(0.08f, 0.92f)) - 0.5f) * w * 0.24f * arch
        val baseFoldX = w * (1f - p)
        val bow = w * 0.13f * arch
        val topX = (baseFoldX + tilt).coerceIn(-w * 0.28f, w + w * 0.10f)
        val botX = (baseFoldX - tilt).coerceIn(-w * 0.28f, w + w * 0.10f)
        val midX = (topX + botX) * 0.5f + bow
        val flapWidth = (w * 0.19f * arch + w * 0.015f).coerceAtMost(w * 0.28f)
        val shadowWidth = (w * 0.16f * arch).coerceAtLeast(1f)

        // 2. Soft cast drop shadow from the curled fold onto the revealed page.
        shadowPath.reset()
        shadowPath.moveTo(topX, 0f)
        shadowPath.quadTo(midX, h * 0.5f, botX, h)
        shadowPath.lineTo(botX + shadowWidth, h)
        shadowPath.quadTo(midX + shadowWidth * 1.18f, h * 0.5f, topX + shadowWidth, 0f)
        shadowPath.close()

        val shadowAlpha = (145f * arch).toInt().coerceIn(0, 155)
        shadowPaint.shader =
            LinearGradient(
                baseFoldX,
                0f,
                baseFoldX + shadowWidth,
                0f,
                intArrayOf(
                    Color.argb(shadowAlpha, 0, 0, 0),
                    Color.argb((shadowAlpha * 0.40f).toInt(), 0, 0, 0),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.40f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawPath(shadowPath, shadowPaint)

        // 3. Un-turned front page clipped smoothly along the curved Bezier fold edge.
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
                drawPage(canvas, frontView)
                canvas.restore()
            } else {
                drawPage(canvas, frontView)
            }

            // Inner crease shadow along the front page approaching the fold crest.
            val innerShadowWidth = max(8f, w * 0.065f * arch)
            val innerAlpha = (85f * arch).toInt().coerceIn(0, 92)
            shadowPaint.shader =
                LinearGradient(
                    baseFoldX - innerShadowWidth,
                    0f,
                    baseFoldX + bow * 0.55f,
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

        // 4. Curled back-of-page paper flap with subtle mirrored live bleed-through + cylinder lighting.
        val flapTopX = topX - flapWidth * 0.85f
        val flapBotX = botX - flapWidth * 0.85f
        val flapMidX = midX - flapWidth * 1.18f

        flapPath.reset()
        flapPath.moveTo(topX, 0f)
        flapPath.quadTo(midX, h * 0.5f, botX, h)
        flapPath.lineTo(flapBotX, h)
        flapPath.quadTo(flapMidX, h * 0.5f, flapTopX, 0f)
        flapPath.close()

        canvas.withClip(flapPath) {
            // Subtle mirrored reverse-side bleed-through using a lightweight alpha layer.
            val layer = canvas.saveLayerAlpha(0f, 0f, w, h, 48)
            canvas.translate(baseFoldX * 2f + bow * 0.3f, 0f)
            canvas.scale(-1f, 1f)
            if (!curlFromRight) {
                canvas.translate(w, 0f)
                canvas.scale(-1f, 1f)
            }
            drawPage(canvas, frontView)
            canvas.restoreToCount(layer)

            // Paper tint matching the active reader background (slightly warmer on light mode).
            val tr = Color.red(paperBackColor)
            val tg = Color.green(paperBackColor)
            val tb = Color.blue(paperBackColor)
            backTintPaint.color = Color.argb(214, tr, tg, tb)
            canvas.drawRect(0f, 0f, w, h, backTintPaint)

            // 3D cylindrical specular highlight crest + folded edge shading.
            val creaseLeft = baseFoldX - flapWidth
            val creaseRight = baseFoldX + bow * 0.7f
            sheenPaint.shader =
                LinearGradient(
                    creaseLeft,
                    0f,
                    creaseRight,
                    0f,
                    intArrayOf(
                        Color.argb((110f * arch).toInt(), 0, 0, 0),
                        Color.argb((130f * arch).toInt(), 255, 255, 255),
                        Color.argb((48f * arch).toInt(), 255, 255, 255),
                        Color.argb((95f * arch).toInt(), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.36f, 0.70f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w, h, sheenPaint)
        }

        // Crisp subtle rim highlight along the turned lip of the curled sheet.
        edgePaint.strokeWidth = max(1.2f, w * 0.0028f)
        edgePaint.color = Color.argb((92f * arch).toInt(), 255, 255, 255)
        canvas.drawPath(flapPath, edgePaint)

        canvas.restore()
    }

    /**
     * Draws a vertical Google Play Books page-curl frame onto [canvas] for [VerticalPagerViewer].
     */
    fun drawVerticalCurl(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        curlFromBottom: Boolean,
        touchXNorm: Float,
        paperBackColor: Int,
        frontView: View,
        backView: View,
        drawPage: (Canvas, View) -> Unit,
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val p = progress.coerceIn(0f, 1f)
        val arch = sin(p * PI).toFloat()

        drawPage(canvas, backView)

        canvas.save()
        if (!curlFromBottom) {
            canvas.translate(0f, h)
            canvas.scale(1f, -1f)
        }

        val tilt = ((touchXNorm.coerceIn(0.08f, 0.92f)) - 0.5f) * h * 0.20f * arch
        val baseFoldY = h * (1f - p)
        val bow = h * 0.11f * arch
        val leftY = (baseFoldY + tilt).coerceIn(-h * 0.25f, h + h * 0.10f)
        val rightY = (baseFoldY - tilt).coerceIn(-h * 0.25f, h + h * 0.10f)
        val midY = (leftY + rightY) * 0.5f + bow
        val flapHeight = (h * 0.17f * arch + h * 0.015f).coerceAtMost(h * 0.26f)
        val shadowHeight = (h * 0.14f * arch).coerceAtLeast(1f)

        shadowPath.reset()
        shadowPath.moveTo(0f, leftY)
        shadowPath.quadTo(w * 0.5f, midY, w, rightY)
        shadowPath.lineTo(w, rightY + shadowHeight)
        shadowPath.quadTo(w * 0.5f, midY + shadowHeight * 1.18f, 0f, leftY + shadowHeight)
        shadowPath.close()

        val shadowAlpha = (140f * arch).toInt().coerceIn(0, 150)
        shadowPaint.shader =
            LinearGradient(
                0f,
                baseFoldY,
                0f,
                baseFoldY + shadowHeight,
                intArrayOf(
                    Color.argb(shadowAlpha, 0, 0, 0),
                    Color.argb((shadowAlpha * 0.38f).toInt(), 0, 0, 0),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.40f, 1f),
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
                drawPage(canvas, frontView)
                canvas.restore()
            } else {
                drawPage(canvas, frontView)
            }
        }

        val flapLeftY = leftY - flapHeight * 0.85f
        val flapRightY = rightY - flapHeight * 0.85f
        val flapMidY = midY - flapHeight * 1.18f
        flapPath.reset()
        flapPath.moveTo(0f, leftY)
        flapPath.quadTo(w * 0.5f, midY, w, rightY)
        flapPath.lineTo(w, flapRightY)
        flapPath.quadTo(w * 0.5f, flapMidY, 0f, flapLeftY)
        flapPath.close()

        canvas.withClip(flapPath) {
            backTintPaint.color = Color.argb(222, Color.red(paperBackColor), Color.green(paperBackColor), Color.blue(paperBackColor))
            canvas.drawRect(0f, 0f, w, h, backTintPaint)
            sheenPaint.shader =
                LinearGradient(
                    0f,
                    baseFoldY - flapHeight,
                    0f,
                    baseFoldY + bow * 0.7f,
                    intArrayOf(
                        Color.argb((105f * arch).toInt(), 0, 0, 0),
                        Color.argb((125f * arch).toInt(), 255, 255, 255),
                        Color.argb((85f * arch).toInt(), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.40f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w, h, sheenPaint)
        }

        edgePaint.strokeWidth = max(1.2f, h * 0.0022f)
        edgePaint.color = Color.argb((88f * arch).toInt(), 255, 255, 255)
        canvas.drawPath(flapPath, edgePaint)

        canvas.restore()
    }
}
