package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.Parcelable
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.view.children
import androidx.viewpager.widget.DirectionalViewPager
import androidx.viewpager.widget.ViewPager
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.viewer.GestureDetectorWithLongTap
import kotlin.math.abs

/**
 * Pager implementation with tap/long-tap handling and a hardware-accelerated, zero-copy
 * Google Play Books-style 3D page-curl effect for both drag gestures and tap/key page turns.
 */
open class Pager(
    context: Context,
    private val isHorizontal: Boolean = true,
    private val isRtlPager: Boolean = false,
) : DirectionalViewPager(context, isHorizontal) {
    /**
     * Tap listener function to execute when a tap is detected.
     */
    var tapListener: ((MotionEvent) -> Unit)? = null

    /**
     * Long tap listener function to execute when a long tap is detected.
     */
    var longTapListener: ((MotionEvent) -> Boolean)? = null

    var isRestoring = false

    /**
     * Selected animation style: [PreferencesHelper.PAGE_TURN_NONE],
     * [PreferencesHelper.PAGE_TURN_SLIDE], or [PreferencesHelper.PAGE_TURN_CURL].
     */
    var pageTurnAnimation: Int = PreferencesHelper.PAGE_TURN_CURL
        set(value) {
            if (field != value) {
                field = value
                if (value != PreferencesHelper.PAGE_TURN_CURL) {
                    cancelCurlAnimator()
                }
                invalidate()
            }
        }

    /**
     * Tint color used for the curled reverse side of the paper (synced with reader background).
     */
    var paperBackColor: Int = Color.rgb(248, 245, 238)

    private val curlRenderer = PageCurlRenderer()
    private var lastTouchYNorm = 0.58f
    private var lastTouchXNorm = 0.58f

    // Track exact live scroll fraction from ViewPager directly instead of fragile scrollX % width.
    private var activeScrollOffset = 0f
    private var isScrollIdle = true

    private var curlAnimator: ValueAnimator? = null
    private var manualCurlActive = false
    private var manualCurlProgress = 0f
    private var manualCurlFromEnd = true
    private var manualCurlTarget = -1
    private var manualFrontView: View? = null
    private var manualBackView: View? = null

    private val internalScrollListener =
        object : ViewPager.OnPageChangeListener {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int,
            ) {
                activeScrollOffset = positionOffset
                if (pageTurnAnimation == PreferencesHelper.PAGE_TURN_CURL && positionOffset > 0f && positionOffset < 1f) {
                    invalidate()
                }
            }

            override fun onPageSelected(position: Int) = Unit

            override fun onPageScrollStateChanged(state: Int) {
                isScrollIdle = state == SCROLL_STATE_IDLE
                if (isScrollIdle) {
                    activeScrollOffset = 0f
                    invalidate()
                }
            }
        }

    init {
        addOnPageChangeListener(internalScrollListener)
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        isRestoring = true
        val currentItem = currentItem
        super.onRestoreInstanceState(state)
        setCurrentItem(currentItem, false)
        isRestoring = false
    }

    /**
     * Gesture listener that implements tap and long tap events.
     */
    private val gestureListener =
        object : GestureDetectorWithLongTap.Listener() {
            override fun onSingleTapConfirmed(ev: MotionEvent): Boolean {
                tapListener?.invoke(ev)
                return true
            }

            override fun onLongTapConfirmed(ev: MotionEvent) {
                val listener = longTapListener
                if (listener != null && listener.invoke(ev)) {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            }
        }

    /**
     * Gesture detector which handles motion events.
     */
    private val gestureDetector = GestureDetectorWithLongTap(context, gestureListener)

    /**
     * Whether the gesture detector is currently enabled.
     */
    private var isGestureDetectorEnabled = true

    /**
     * Dispatches a touch event.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (height > 0 && width > 0) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    lastTouchYNorm = (ev.y / height.toFloat()).coerceIn(0.08f, 0.92f)
                    lastTouchXNorm = (ev.x / width.toFloat()).coerceIn(0.08f, 0.92f)
                }
            }
        }
        if (manualCurlActive && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            // Complete pending tap turn cleanly before handling a new drag/tap.
            finishCurlImmediately()
        }
        val handled = super.dispatchTouchEvent(ev)
        if (isGestureDetectorEnabled) {
            gestureDetector.onTouchEvent(ev)
        }
        return handled
    }

    /**
     * Animates a programmatic page turn (tap, key, gamepad) using the Google Play Books-style
     * zero-copy page-curl effect when enabled and adjacent child views are laid out.
     */
    fun turnToItemWithCurl(
        targetItem: Int,
        animated: Boolean,
    ) {
        val count = adapter?.count ?: 0
        if (targetItem !in 0 until count || targetItem == currentItem) {
            setCurrentItem(targetItem, animated)
            return
        }
        if (pageTurnAnimation == PreferencesHelper.PAGE_TURN_NONE) {
            cancelCurlAnimator()
            setCurrentItem(targetItem, false)
            return
        }
        if (!animated && pageTurnAnimation != PreferencesHelper.PAGE_TURN_CURL) {
            cancelCurlAnimator()
            setCurrentItem(targetItem, false)
            return
        }
        if (pageTurnAnimation != PreferencesHelper.PAGE_TURN_CURL || abs(targetItem - currentItem) != 1 || width <= 0 || height <= 0) {
            setCurrentItem(targetItem, true)
            return
        }

        // Complete any previous curl before starting a rapid consecutive turn.
        if (manualCurlActive) {
            finishCurlImmediately()
        }

        val currentView = findChildForViewportOffset(0)
        val direction = if (targetItem > currentItem) 1 else -1
        val targetView = findChildForViewportOffset(direction)
        if (currentView == null || targetView == null || currentView === targetView) {
            setCurrentItem(targetItem, true)
            return
        }

        manualFrontView = currentView
        manualBackView = targetView
        manualCurlActive = true
        manualCurlProgress = 0f
        manualCurlTarget = targetItem
        manualCurlFromEnd = targetItem > currentItem

        curlAnimator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 380L
                interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
                addUpdateListener { anim ->
                    manualCurlProgress = anim.animatedValue as Float
                    invalidate()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        private var cancelled = false

                        override fun onAnimationCancel(animation: Animator) {
                            cancelled = true
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            val target = manualCurlTarget
                            manualCurlActive = false
                            manualCurlTarget = -1
                            manualFrontView = null
                            manualBackView = null
                            curlAnimator = null
                            if (!cancelled && target >= 0) {
                                setCurrentItem(target, false)
                            }
                            invalidate()
                        }
                    },
                )
                start()
            }
    }

    private fun finishCurlImmediately() {
        val target = manualCurlTarget
        val anim = curlAnimator
        curlAnimator = null
        manualCurlActive = false
        manualCurlTarget = -1
        manualFrontView = null
        manualBackView = null
        anim?.cancel()
        if (target >= 0) {
            setCurrentItem(target, false)
        }
        invalidate()
    }

    private fun cancelCurlAnimator() {
        curlAnimator?.cancel()
        curlAnimator = null
        manualCurlActive = false
        manualCurlTarget = -1
        manualFrontView = null
        manualBackView = null
    }

    private fun findChildForViewportOffset(offsetFromCurrent: Int): View? {
        if (width <= 0 || height <= 0) return null
        val center =
            if (isHorizontal) {
                scrollX + width * 0.5f + offsetFromCurrent * width
            } else {
                scrollY + height * 0.5f + offsetFromCurrent * height
            }
        var bestView: View? = null
        var bestDist = Float.MAX_VALUE
        for (child in children) {
            val childCenter =
                if (isHorizontal) {
                    (child.left + child.right) * 0.5f
                } else {
                    (child.top + child.bottom) * 0.5f
                }
            val dist = abs(childCenter - center)
            if (dist < bestDist) {
                bestDist = dist
                bestView = child
            }
        }
        val maxDist = (if (isHorizontal) width else height) * 0.75f
        return if (bestDist <= maxDist) bestView else null
    }

    /**
     * Draws a child view aligned to `(0, 0)` of the viewport (regardless of its ViewPager offset).
     */
    private fun drawAlignedPage(
        canvas: Canvas,
        pageView: View,
        drawingTime: Long,
    ) {
        val saved = canvas.save()
        canvas.translate(-pageView.left.toFloat(), -pageView.top.toFloat())
        drawChild(canvas, pageView, drawingTime)
        canvas.restoreToCount(saved)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (pageTurnAnimation != PreferencesHelper.PAGE_TURN_CURL || width <= 0 || height <= 0) {
            super.dispatchDraw(canvas)
            return
        }

        val frameTime = drawingTime

        // 1. Programmatic tap/key curl animation.
        val mFront = manualFrontView
        val mBack = manualBackView
        if (manualCurlActive && mFront != null && mBack != null) {
            val saved = canvas.save()
            canvas.translate(scrollX.toFloat(), scrollY.toFloat())
            val drawFn: (Canvas, View) -> Unit = { c, v -> drawAlignedPage(c, v, frameTime) }
            if (isHorizontal) {
                curlRenderer.drawHorizontalCurl(
                    canvas = canvas,
                    width = width,
                    height = height,
                    progress = manualCurlProgress,
                    curlFromRight = manualCurlFromEnd,
                    touchYNorm = lastTouchYNorm,
                    paperBackColor = paperBackColor,
                    frontView = mFront,
                    backView = mBack,
                    drawPage = drawFn,
                )
            } else {
                curlRenderer.drawVerticalCurl(
                    canvas = canvas,
                    width = width,
                    height = height,
                    progress = manualCurlProgress,
                    curlFromBottom = manualCurlFromEnd,
                    touchXNorm = lastTouchXNorm,
                    paperBackColor = paperBackColor,
                    frontView = mFront,
                    backView = mBack,
                    drawPage = drawFn,
                )
            }
            canvas.restoreToCount(saved)
            return
        }

        // 2. Interactive finger-drag curl synced directly with ViewPager's scroll offset.
        val pageSize = if (isHorizontal) width else height
        val scroll = if (isHorizontal) scrollX else scrollY
        val isBetweenPages =
            (!isScrollIdle || (activeScrollOffset > 0.002f && activeScrollOffset < 0.998f)) &&
                childCount >= 2

        if (isBetweenPages && pageSize > 0) {
            val pair = findAdjacentVisibleChildren(scroll, pageSize)
            if (pair != null) {
                val (firstView, secondView, fraction) = pair
                if (fraction > 0.002f && fraction < 0.998f) {
                    val frontView = if (isRtlPager) secondView else firstView
                    val backView = if (isRtlPager) firstView else secondView
                    val progress = if (isRtlPager) 1f - fraction else fraction
                    val curlFromEnd = !isRtlPager
                    val drawFn: (Canvas, View) -> Unit = { c, v -> drawAlignedPage(c, v, frameTime) }

                    val saved = canvas.save()
                    canvas.translate(scrollX.toFloat(), scrollY.toFloat())
                    if (isHorizontal) {
                        curlRenderer.drawHorizontalCurl(
                            canvas = canvas,
                            width = width,
                            height = height,
                            progress = progress,
                            curlFromRight = curlFromEnd,
                            touchYNorm = lastTouchYNorm,
                            paperBackColor = paperBackColor,
                            frontView = frontView,
                            backView = backView,
                            drawPage = drawFn,
                        )
                    } else {
                        curlRenderer.drawVerticalCurl(
                            canvas = canvas,
                            width = width,
                            height = height,
                            progress = progress,
                            curlFromBottom = curlFromEnd,
                            touchXNorm = lastTouchXNorm,
                            paperBackColor = paperBackColor,
                            frontView = frontView,
                            backView = backView,
                            drawPage = drawFn,
                        )
                    }
                    canvas.restoreToCount(saved)
                    return
                }
            }
        }

        super.dispatchDraw(canvas)
    }

    /**
     * Finds the two adjacent laid-out child views straddling the current viewport scroll position,
     * along with the exact normalized scroll fraction `[0f, 1f]` between them.
     * Works regardless of ViewPager page margins or non-zero initial scroll offsets.
     */
    private fun findAdjacentVisibleChildren(
        scroll: Int,
        pageSize: Int,
    ): Triple<View, View, Float>? {
        var leftView: View? = null
        var leftCoord = Int.MIN_VALUE
        var rightView: View? = null
        var rightCoord = Int.MAX_VALUE

        for (child in children) {
            val c = if (isHorizontal) child.left else child.top
            if (c <= scroll && c > leftCoord) {
                leftCoord = c
                leftView = child
            }
            if (c > scroll && c < rightCoord) {
                rightCoord = c
                rightView = child
            }
        }

        if (leftView == null || rightView == null || leftView === rightView) return null
        val span = (rightCoord - leftCoord).coerceAtLeast(1)
        if (span > pageSize * 1.5f) return null
        val fraction = ((scroll - leftCoord).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return Triple(leftView, rightView, fraction)
    }

    override fun onDetachedFromWindow() {
        cancelCurlAnimator()
        super.onDetachedFromWindow()
    }

    /**
     * Whether the given [ev] should be intercepted. Only used to prevent crashes when child
     * views manipulate [requestDisallowInterceptTouchEvent].
     */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
        try {
            super.onInterceptTouchEvent(ev)
        } catch (e: IllegalArgumentException) {
            false
        }

    /**
     * Handles a touch event. Only used to prevent crashes when child views manipulate
     * [requestDisallowInterceptTouchEvent].
     */
    override fun onTouchEvent(ev: MotionEvent): Boolean =
        try {
            super.onTouchEvent(ev)
        } catch (e: IllegalArgumentException) {
            false
        }

    /**
     * Executes the given key event when this pager has focus. Just do nothing because the reader
     * already dispatches key events to the viewer and has more control than this method.
     */
    override fun executeKeyEvent(event: KeyEvent): Boolean {
        // Disable viewpager's default key event handling
        return false
    }

    /**
     * Enables or disables the gesture detector.
     */
    fun setGestureDetectorEnabled(enabled: Boolean) {
        isGestureDetectorEnabled = enabled
    }
}
