package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.core.view.updateLayoutParams
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.navigationrail.NavigationRailView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Centralized frosted glassmorphism styling helpers that adapt cleanly to every theme
 * (Light, Dark, AMOLED, Monet, and all built-in palettes) and fall back cleanly to crisp
 * solid Material 3 surfaces when [PreferencesHelper.glassmorphismEnabled] is turned off.
 */
object Glassmorphism {
    fun isEnabled(): Boolean =
        try {
            Injekt.get<PreferencesHelper>().glassmorphismEnabled().get()
        } catch (_: Throwable) {
            true
        }

    @ColorInt
    private fun baseSurfaceColor(context: Context): Int = context.getResourceColor(R.attr.colorSurfaceContainer)

    private fun isDarkSurface(
        context: Context,
        @ColorInt surface: Int,
    ): Boolean = ColorUtils.calculateLuminance(surface) < 0.45 || context.isInNightMode()

    /**
     * Builds a frosted translucent surface drawable with a subtle vertical ambient sheen and
     * a crisp 1dp specular hairline border.
     */
    fun createGlassDrawable(
        context: Context,
        cornerRadiusDp: Float = 24f,
        topLeftDp: Float? = null,
        topRightDp: Float? = null,
        bottomRightDp: Float? = null,
        bottomLeftDp: Float? = null,
        fillAlpha: Int? = null,
        strokeAlpha: Int? = null,
        @ColorInt tintOverride: Int? = null,
        withStroke: Boolean = true,
    ): Drawable {
        val base = tintOverride ?: baseSurfaceColor(context)
        val dark = isDarkSurface(context, base)

        val alpha = fillAlpha ?: if (dark) 186 else 208
        val topHighlight =
            if (dark) {
                ColorUtils.blendARGB(base, Color.WHITE, 0.12f)
            } else {
                ColorUtils.blendARGB(base, Color.WHITE, 0.45f)
            }
        val bottomShade =
            if (dark) {
                ColorUtils.blendARGB(base, Color.BLACK, 0.12f)
            } else {
                ColorUtils.blendARGB(base, base, 0.0f)
            }

        val topColor = ColorUtils.setAlphaComponent(topHighlight, (alpha + 14).coerceAtMost(245))
        val bottomColor = ColorUtils.setAlphaComponent(bottomShade, alpha.coerceIn(0, 240))

        val defaultPx = cornerRadiusDp.dpToPx
        val tl = (topLeftDp ?: cornerRadiusDp).dpToPx
        val tr = (topRightDp ?: cornerRadiusDp).dpToPx
        val br = (bottomRightDp ?: cornerRadiusDp).dpToPx
        val bl = (bottomLeftDp ?: cornerRadiusDp).dpToPx

        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor),
        ).apply {
            if (topLeftDp != null || topRightDp != null || bottomRightDp != null || bottomLeftDp != null) {
                cornerRadii = floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)
            } else {
                cornerRadius = defaultPx
            }
            if (withStroke) {
                val borderBase =
                    if (dark) {
                        Color.WHITE
                    } else {
                        ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.35f)
                    }
                val bAlpha = strokeAlpha ?: if (dark) 44 else 110
                setStroke(maxOf(1, 1.dpToPx), ColorUtils.setAlphaComponent(borderBase, bAlpha))
            }
        }
    }

    /**
     * Computes a readable translucent frosted fill color for flat chrome bars/overlays.
     */
    @ColorInt
    fun glassBarColor(
        context: Context,
        darkAlpha: Int = 188,
        lightAlpha: Int = 212,
        @ColorInt tintOverride: Int? = null,
    ): Int {
        val base = tintOverride ?: baseSurfaceColor(context)
        val dark = isDarkSurface(context, base)
        return ColorUtils.setAlphaComponent(base, if (dark) darkAlpha else lightAlpha)
    }

    /**
     * Applies glass styling (or crisp solid fallback) to a floating [MaterialCardView].
     */
    fun styleCard(
        card: MaterialCardView,
        cornerRadiusDp: Float = 20f,
        fillAlpha: Int? = null,
        strokeAlpha: Int? = null,
        elevationDp: Float = 2f,
    ) {
        val context = card.context
        card.radius = cornerRadiusDp.dpToPx
        if (!isEnabled()) {
            card.setCardBackgroundColor(baseSurfaceColor(context))
            card.strokeWidth = 0
            card.cardElevation = 0f
            return
        }
        val base = baseSurfaceColor(context)
        val dark = isDarkSurface(context, base)
        val alpha = fillAlpha ?: if (dark) 182 else 212
        val blended =
            if (dark) {
                ColorUtils.blendARGB(base, Color.WHITE, 0.06f)
            } else {
                ColorUtils.blendARGB(base, Color.WHITE, 0.35f)
            }
        card.setCardBackgroundColor(ColorUtils.setAlphaComponent(blended, alpha))
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.32f)
            }
        card.strokeWidth = maxOf(1, 1.dpToPx)
        card.strokeColor = ColorUtils.setAlphaComponent(borderBase, strokeAlpha ?: if (dark) 38 else 96)
        card.cardElevation = elevationDp.dpToPx
    }

    /**
     * Applies glass styling to a Material icon button (such as the toolbar filter pill button).
     */
    fun styleIconButton(button: MaterialButton) {
        val context = button.context
        if (!isEnabled()) {
            button.strokeWidth = 0
            return
        }
        val base = baseSurfaceColor(context)
        val dark = isDarkSurface(context, base)
        val fill =
            if (dark) {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, Color.WHITE, 0.08f), 192)
            } else {
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, Color.WHITE, 0.35f), 212)
            }
        button.backgroundTintList = ColorStateList.valueOf(fill)
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.32f)
            }
        button.strokeWidth = maxOf(1, 1.dpToPx)
        button.strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(borderBase, if (dark) 40 else 96))
        button.cornerRadius = 26.dpToPx
    }

    /**
     * Styles the main bottom navigation bar as a floating frosted glass pill dock when enabled,
     * or keeps the standard full-width solid bar when disabled.
     */
    fun styleBottomNav(
        bottomNav: BottomNavigationView,
        bottomInset: Int,
    ) {
        val context = bottomNav.context
        if (!isEnabled()) {
            bottomNav.background = null
            bottomNav.setBackgroundColor(baseSurfaceColor(context))
            bottomNav.elevation = 0f
            bottomNav.clipToOutline = false
            bottomNav.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = 0
                marginEnd = 0
                bottomMargin = 0
            }
            bottomNav.setPadding(
                bottomNav.paddingLeft,
                bottomNav.paddingTop,
                bottomNav.paddingRight,
                bottomInset,
            )
            return
        }

        bottomNav.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 28f,
                fillAlpha = if (isDarkSurface(context, baseSurfaceColor(context))) 196 else 220,
                strokeAlpha = if (isDarkSurface(context, baseSurfaceColor(context))) 48 else 120,
            )
        bottomNav.elevation = 8f.dpToPx
        bottomNav.clipToOutline = true
        val hMargin = 14.dpToPx
        val bMargin = 10.dpToPx + bottomInset
        bottomNav.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = hMargin
            marginEnd = hMargin
            bottomMargin = bMargin
        }
        bottomNav.setPadding(
            bottomNav.paddingLeft,
            bottomNav.paddingTop,
            bottomNav.paddingRight,
            0,
        )
    }

    /**
     * Styles the tablet navigation rail with a subtle frosted glass finish.
     */
    fun styleSideNav(sideNav: NavigationRailView) {
        val context = sideNav.context
        if (!isEnabled()) {
            sideNav.setBackgroundColor(baseSurfaceColor(context))
            sideNav.elevation = 0f
            return
        }
        sideNav.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 0f,
                topRightDp = 24f,
                bottomRightDp = 24f,
                fillAlpha = if (isDarkSurface(context, baseSurfaceColor(context))) 192 else 218,
                strokeAlpha = if (isDarkSurface(context, baseSurfaceColor(context))) 36 else 96,
            )
        sideNav.elevation = 6f.dpToPx
    }

    /**
     * Applies a subtle frosted blur on API 31+ strictly to pure backdrop overlay views
     * (never views containing text).
     */
    fun applyBackdropBlur(
        view: View,
        radiusPx: Float = 18f,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.setRenderEffect(
                if (isEnabled()) {
                    RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                } else {
                    null
                },
            )
        }
    }
}
