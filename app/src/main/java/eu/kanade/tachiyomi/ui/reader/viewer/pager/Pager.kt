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
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.viewer.GestureDetectorWithLongTap
import kotlin.math.abs

/**
 * Pager implementation that listens for tap and long tap, allows temporarily disabling touch
 * events for zoomable child views, and renders a Google Play Books-style 3D page-curl effect
 * during horizontal or vertical page turns when [pageTurnAnimation] is set to
 * [PreferencesHelper.PAGE_TURN_CURL].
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
                    curlRenderer.clear()
                    invalidate()
                }
            }
        }

    /**
     * Tint color used for the curled reverse side of the paper (synced with reader background).
     */
    var paperBackColor: Int = Color.rgb(248, 245, 238)

    private val curlRenderer = PageCurlRenderer()
    private var lastTouchYNorm = 0.58f
    private var lastTouchXNorm = 0.58f
    private var dragCurlActive = false

    private var curlAnimator: ValueAnimator? = null
    private var manualCurlActive = false
    private var manualCurlProgress = 0f
    private var manualCurlFromEnd = true
    private var manualCurlTarget = -1
    private var isScrollIdle = true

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
            cancelCurlAnimator()
        }
        val handled = super.dispatchTouchEvent(ev)
        if (isGestureDetectorEnabled) {
            gestureDetector.onTouchEvent(ev)
        }
        return handled
    }

    fun onPagerScrollStateChanged(state: Int) {
        isScrollIdle = state == SCROLL_STATE_IDLE
        if (isScrollIdle && !manualCurlActive) {
            dragCurlActive = false
            curlRenderer.clear()
            invalidate()
        }
    }

    /**
     * Animates a programmatic page turn (tap, key, gamepad) using the Google Play Books-style
     * page-curl effect when enabled and child views are available. Falls back gracefully to
     * standard [setCurrentItem] otherwise.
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
        if (!animated || pageTurnAnimation == PreferencesHelper.PAGE_TURN_NONE) {
            cancelCurlAnimator()
            setCurrentItem(targetItem, false)
            return
        }
        if (pageTurnAnimation != PreferencesHelper.PAGE_TURN_CURL || abs(targetItem - currentItem) != 1 || width <= 0 || height <= 0) {
            setCurrentItem(targetItem, true)
            return
        }

        val currentView = findChildForOffset(0)
        val direction = if (targetItem > currentItem) 1 else -1
        val targetView = findChildForOffset(direction)
        if (currentView == null || targetView == null) {
            setCurrentItem(targetItem, true)
            return
        }

        cancelCurlAnimator()
        if (!curlRenderer.captureIfNeeded(currentView, targetView, width, height)) {
            setCurrentItem(targetItem, true)
            return
        }

        manualCurlActive = true
        manualCurlProgress = 0f
        manualCurlTarget = targetItem
        manualCurlFromEnd = targetItem > currentItem

        curlAnimator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 420L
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
                            curlRenderer.clear()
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

    private fun cancelCurlAnimator() {
        curlAnimator?.cancel()
        curlAnimator = null
        manualCurlActive = false
        manualCurlTarget = -1
    }

    private fun findChildForOffset(offsetFromCurrent: Int): View? {
        if (width <= 0 || height <= 0) return null
        val targetCoord =
            if (isHorizontal) {
                scrollX + offsetFromCurrent * width
            } else {
                scrollY + offsetFromCurrent * height
            }
        var bestView: View? = null
        var bestDist = Int.MAX_VALUE
        for (child in children) {
            val childCoord = if (isHorizontal) child.left else child.top
            val dist = abs(childCoord - targetCoord)
            if (dist < bestDist) {
                bestDist = dist
                bestView = child
            }
        }
        val tolerance = (if (isHorizontal) width else height) / 2
        return if (bestDist <= tolerance) bestView else null
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (pageTurnAnimation != PreferencesHelper.PAGE_TURN_CURL || width <= 0 || height <= 0) {
            super.dispatchDraw(canvas)
            return
        }

        // Programmatic tap/key curl animation overlay.
        if (manualCurlActive) {
            super.dispatchDraw(canvas)
            val saved = canvas.save()
            canvas.translate(scrollX.toFloat(), scrollY.toFloat())
            if (isHorizontal) {
                curlRenderer.drawHorizontalCurl(
                    canvas = canvas,
                    width = width,
                    height = height,
                    progress = manualCurlProgress,
                    curlFromRight = manualCurlFromEnd,
                    touchYNorm = lastTouchYNorm,
                    paperBackColor = paperBackColor,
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
                )
            }
            canvas.restoreToCount(saved)
            return
        }

        // Interactive finger-drag curl synced directly with DirectionalViewPager's scroll offset.
        val pageSize = if (isHorizontal) width else height
        val scroll = if (isHorizontal) scrollX else scrollY
        val remainder = scroll % pageSize
        val isBetweenPages = !isScrollIdle && remainder != 0 && childCount >= 2

        if (isBetweenPages) {
            val firstIdx = scroll / pageSize
            val firstCoord = firstIdx * pageSize
            val firstView = findNearestChildToCoord(firstCoord)
            val secondView = findNearestChildToCoord(firstCoord + pageSize)
            val fraction = ((scroll - firstCoord).toFloat() / pageSize.toFloat()).coerceIn(0f, 1f)

            if (firstView != null && secondView != null && firstView !== secondView && fraction > 0.002f && fraction < 0.998f) {
                val frontView = if (isRtlPager) secondView else firstView
                val backView = if (isRtlPager) firstView else secondView
                val progress = if (isRtlPager) 1f - fraction else fraction
                val curlFromEnd = !isRtlPager

                if (curlRenderer.captureIfNeeded(frontView, backView, width, height)) {
                    dragCurlActive = true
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
                        )
                    }
                    canvas.restoreToCount(saved)
                    return
                }
            }
        } else if (dragCurlActive && isScrollIdle) {
            dragCurlActive = false
            curlRenderer.clear()
        }

        super.dispatchDraw(canvas)
    }

    private fun findNearestChildToCoord(coord: Int): View? {
        var best: View? = null
        var bestDist = Int.MAX_VALUE
        for (child in children) {
            val c = if (isHorizontal) child.left else child.top
            val d = abs(c - coord)
            if (d < bestDist) {
                bestDist = d
                best = child
            }
        }
        val tolerance = (if (isHorizontal) width else height) / 2
        return if (bestDist <= tolerance) best else null
    }

    override fun onDetachedFromWindow() {
        cancelCurlAnimator()
        curlRenderer.clear()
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
