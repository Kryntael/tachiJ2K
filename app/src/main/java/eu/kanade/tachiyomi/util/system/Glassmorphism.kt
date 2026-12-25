package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.core.view.updateLayoutParams
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.navigationrail.NavigationRailView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Cohesive Liquid Glass design system adapted for Light, Dark, AMOLED, Monet, and all
 * built-in themes. Automatically falls back to crisp solid Material 3 surfaces when
 * [PreferencesHelper.glassmorphismEnabled] is disabled.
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

    @ColorInt
    private fun primaryColor(context: Context): Int = context.getResourceColor(R.attr.colorPrimary)

    @ColorInt
    private fun secondaryColor(context: Context): Int = context.getResourceColor(R.attr.colorSecondary)

    @ColorInt
    private fun backgroundColor(context: Context): Int = context.getResourceColor(R.attr.background)

    private fun isDarkSurface(context: Context): Boolean =
        ColorUtils.calculateLuminance(backgroundColor(context)) < 0.45 || context.isInNightMode()

    /**
     * Lifted frosted glass base tint that remains unmistakably visible even on pure `#000000` AMOLED.
     */
    @ColorInt
    private fun frostedBaseColor(
        context: Context,
        @ColorInt tintOverride: Int? = null,
    ): Int {
        val dark = isDarkSurface(context)
        val primary = primaryColor(context)
        val surface = tintOverride ?: baseSurfaceColor(context)
        return if (dark) {
            val lifted = ColorUtils.blendARGB(surface, Color.rgb(38, 44, 62), 0.52f)
            ColorUtils.blendARGB(lifted, primary, 0.08f)
        } else {
            val lifted = ColorUtils.blendARGB(surface, Color.WHITE, 0.62f)
            ColorUtils.blendARGB(lifted, primary, 0.04f)
        }
    }

    /**
     * Builds a layered Liquid Glass drawable:
     * 1. Directional specular rim border (bright top-left catch-light -> soft bottom-right accent)
     * 2. Frosted translucent body gradient (lifted upper edge -> richer lower edge)
     * 3. Subtle glossy inner top sheen band
     */
    fun createGlassDrawable(
        context: Context,
        cornerRadiusDp: Float = 20f,
        topLeftDp: Float? = null,
        topRightDp: Float? = null,
        bottomRightDp: Float? = null,
        bottomLeftDp: Float? = null,
        fillAlpha: Int? = null,
        strokeAlpha: Int? = null,
        @ColorInt tintOverride: Int? = null,
        withStroke: Boolean = true,
    ): Drawable {
        val dark = isDarkSurface(context)
        val primary = primaryColor(context)
        val frosted = frostedBaseColor(context, tintOverride)

        val alpha = fillAlpha ?: if (dark) 208 else 222
        val topFill =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(frosted, Color.WHITE, if (dark) 0.14f else 0.55f),
                (alpha + 14).coerceAtMost(248),
            )
        val bottomFill =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(frosted, Color.BLACK, if (dark) 0.12f else 0.02f),
                alpha.coerceIn(0, 244),
            )

        val tl = (topLeftDp ?: cornerRadiusDp).dpToPx
        val tr = (topRightDp ?: cornerRadiusDp).dpToPx
        val br = (bottomRightDp ?: cornerRadiusDp).dpToPx
        val bl = (bottomLeftDp ?: cornerRadiusDp).dpToPx
        val hasCustomRadii = topLeftDp != null || topRightDp != null || bottomRightDp != null || bottomLeftDp != null
        val radii = floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)

        val fillDrawable =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(topFill, bottomFill),
            ).apply {
                if (hasCustomRadii) {
                    cornerRadii = radii
                } else {
                    cornerRadius = cornerRadiusDp.dpToPx
                }
            }

        // Subtle inner upper specular sheen (gives the signature liquid-glass lighting).
        val sheenDrawable =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(if (dark) 30 else 90, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                ),
            ).apply {
                if (hasCustomRadii) {
                    cornerRadii = radii
                } else {
                    cornerRadius = cornerRadiusDp.dpToPx
                }
            }

        if (!withStroke) {
            return LayerDrawable(arrayOf(fillDrawable, sheenDrawable))
        }

        val bAlpha = strokeAlpha ?: if (dark) 78 else 140
        val rimStart = ColorUtils.setAlphaComponent(Color.WHITE, bAlpha)
        val rimMid = ColorUtils.setAlphaComponent(Color.WHITE, (bAlpha * 0.28f).toInt())
        val rimEnd = ColorUtils.setAlphaComponent(primary, (bAlpha * 0.52f).toInt())

        val strokePx = maxOf(1, 1.dpToPx)
        val borderDrawable =
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(rimStart, rimMid, rimEnd),
            ).apply {
                if (hasCustomRadii) {
                    cornerRadii = radii
                } else {
                    cornerRadius = cornerRadiusDp.dpToPx
                }
            }

        val layers = LayerDrawable(arrayOf(borderDrawable, fillDrawable, sheenDrawable))
        layers.setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
        layers.setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
        return layers
    }

    /**
     * Builds a primary-accent frosted tinted glass pill (used for the floating category jumper
     * and highlighted controls instead of harsh flat opaque solid blocks).
     */
    fun createTintedGlassDrawable(
        context: Context,
        cornerRadiusDp: Float = 24f,
        fillAlpha: Int? = null,
    ): Drawable {
        val dark = isDarkSurface(context)
        val primary = primaryColor(context)
        val alpha = fillAlpha ?: if (dark) 168 else 198
        val topTint =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(primary, Color.WHITE, if (dark) 0.16f else 0.28f),
                (alpha + 20).coerceAtMost(240),
            )
        val bottomTint =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(primary, Color.BLACK, if (dark) 0.22f else 0.06f),
                alpha.coerceIn(0, 232),
            )
        val strokePx = maxOf(1, 1.dpToPx)
        val border =
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 145 else 185),
                    ColorUtils.setAlphaComponent(primary, 90),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 62 else 110),
                ),
            ).apply { cornerRadius = cornerRadiusDp.dpToPx }

        val fill =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(topTint, bottomTint),
            ).apply { cornerRadius = cornerRadiusDp.dpToPx }

        val sheen =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(if (dark) 52 else 95, 255, 255, 255), Color.TRANSPARENT, Color.TRANSPARENT),
            ).apply { cornerRadius = cornerRadiusDp.dpToPx }

        return LayerDrawable(arrayOf(border, fill, sheen)).apply {
            setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
            setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
        }
    }

    /**
     * Soft ambient dual-radial backdrop drawn behind dark/AMOLED screens when glassmorphism is ON,
     * giving every frosted glass card, bar, sheet, and floating pill real atmospheric color to refract.
     */
    fun createAmbientBackdrop(context: Context): Drawable {
        val bg = backgroundColor(context)
        val dark = isDarkSurface(context)
        val primary = primaryColor(context)
        val secondary = secondaryColor(context)
        if (!dark) {
            return AmbientBackdropDrawable(
                baseColor = bg,
                orb1Color = ColorUtils.setAlphaComponent(primary, 22),
                orb2Color = ColorUtils.setAlphaComponent(secondary, 18),
            )
        }
        return AmbientBackdropDrawable(
            baseColor = bg,
            orb1Color = ColorUtils.setAlphaComponent(primary, 42),
            orb2Color = ColorUtils.setAlphaComponent(secondary, 30),
        )
    }

    private class AmbientBackdropDrawable(
        @ColorInt private val baseColor: Int,
        @ColorInt private val orb1Color: Int,
        @ColorInt private val orb2Color: Int,
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            paint.shader = null
            paint.color = baseColor
            canvas.drawRect(bounds, paint)

            val r1 = maxOf(w, h) * 0.62f
            paint.shader =
                RadialGradient(
                    w * 0.14f,
                    h * 0.10f,
                    r1,
                    intArrayOf(orb1Color, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(bounds, paint)

            val r2 = maxOf(w, h) * 0.56f
            paint.shader =
                RadialGradient(
                    w * 0.88f,
                    h * 0.78f,
                    r2,
                    intArrayOf(orb2Color, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(bounds, paint)
            paint.shader = null
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
    }

    /**
     * Computes a readable translucent frosted fill color for flat chrome bars/overlays.
     */
    @ColorInt
    fun glassBarColor(
        context: Context,
        darkAlpha: Int = 204,
        lightAlpha: Int = 224,
        @ColorInt tintOverride: Int? = null,
    ): Int {
        val frosted = frostedBaseColor(context, tintOverride)
        val dark = isDarkSurface(context)
        return ColorUtils.setAlphaComponent(frosted, if (dark) darkAlpha else lightAlpha)
    }

    /**
     * Applies Liquid Glass styling (or crisp solid fallback) to a [MaterialCardView].
     */
    fun styleCard(
        card: MaterialCardView,
        cornerRadiusDp: Float = 20f,
        fillAlpha: Int? = null,
        strokeAlpha: Int? = null,
        elevationDp: Float = 3f,
    ) {
        val context = card.context
        card.radius = cornerRadiusDp.dpToPx
        if (!isEnabled()) {
            card.setCardBackgroundColor(baseSurfaceColor(context))
            card.strokeWidth = 0
            card.cardElevation = 0f
            return
        }
        val dark = isDarkSurface(context)
        val frosted = frostedBaseColor(context)
        val alpha = fillAlpha ?: if (dark) 202 else 224
        card.setCardBackgroundColor(ColorUtils.setAlphaComponent(frosted, alpha))
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.35f)
            }
        card.strokeWidth = maxOf(1, 1.dpToPx)
        card.strokeColor = ColorUtils.setAlphaComponent(borderBase, strokeAlpha ?: if (dark) 62 else 118)
        card.cardElevation = elevationDp.dpToPx
    }

    /**
     * Styles a library category header container as a sleek floating frosted glass card
     * (or restores the clean flat transparent row when glassmorphism is off).
     */
    fun styleCategoryHeader(
        container: View,
        contentLayout: View,
    ) {
        val context = container.context
        if (!isEnabled()) {
            container.setBackgroundColor(backgroundColor(context))
            contentLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = 0
                marginEnd = 0
                topMargin = 0
                bottomMargin = 0
            }
            contentLayout.setBackgroundResource(R.drawable.list_item_selector)
            contentLayout.elevation = 0f
            return
        }
        container.setBackgroundColor(Color.TRANSPARENT)
        contentLayout.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 18f,
                fillAlpha = if (isDarkSurface(context)) 186 else 210,
                strokeAlpha = if (isDarkSurface(context)) 64 else 120,
            )
        contentLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = 10.dpToPx
            marginEnd = 10.dpToPx
            topMargin = 4.dpToPx
            bottomMargin = 4.dpToPx
        }
        contentLayout.elevation = 2f.dpToPx
    }

    /**
     * Styles the floating category jumper pill (`^ [tag] v`) as a primary-tinted frosted glass pill.
     */
    fun styleJumperPill(
        card: MaterialCardView,
        group: MaterialButtonGroup,
        vararg buttons: MaterialButton,
    ) {
        val context = card.context
        if (!isEnabled()) {
            card.radius = 18f.dpToPx
            card.strokeWidth = 0
            card.cardElevation = 6f.dpToPx
            group.setBackgroundColor(primaryColor(context))
            return
        }
        card.radius = 24f.dpToPx
        card.setCardBackgroundColor(Color.TRANSPARENT)
        card.strokeWidth = 0
        card.cardElevation = 10f.dpToPx
        group.background = createTintedGlassDrawable(context, cornerRadiusDp = 24f)
        val iconTint = ColorStateList.valueOf(Color.WHITE)
        buttons.forEach { it.iconTint = iconTint }
    }

    /**
     * Styles a frosted rounded bottom sheet container (such as the Library filter sheet).
     */
    fun styleBottomSheet(sheet: View) {
        val context = sheet.context
        if (!isEnabled()) {
            sheet.setBackgroundResource(R.drawable.bottom_sheet_rounded_background)
            return
        }
        sheet.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 0f,
                topLeftDp = 28f,
                topRightDp = 28f,
                fillAlpha = if (isDarkSurface(context)) 228 else 238,
                strokeAlpha = if (isDarkSurface(context)) 82 else 140,
            )
        sheet.elevation = 12f.dpToPx
        sheet.clipToOutline = true
    }

    /**
     * Styles a compact pill button inside a frosted sheet or bar.
     */
    fun styleGlassPill(
        view: View,
        cornerRadiusDp: Float = 99f,
    ) {
        val context = view.context
        if (!isEnabled()) return
        view.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = cornerRadiusDp,
                fillAlpha = if (isDarkSurface(context)) 142 else 185,
                strokeAlpha = if (isDarkSurface(context)) 68 else 120,
            )
    }

    /**
     * Styles a [MaterialButton] with frosted glass fill and specular rim while preserving
     * Material's built-in ripple, padding, and icon tinting.
     */
    fun styleGlassButton(
        button: MaterialButton,
        cornerRadiusDp: Float = 16f,
    ) {
        val context = button.context
        if (!isEnabled()) {
            button.strokeWidth = 0
            return
        }
        val dark = isDarkSurface(context)
        val frosted = frostedBaseColor(context)
        button.backgroundTintList =
            ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(frosted, if (dark) 164 else 198),
            )
        button.strokeWidth = maxOf(1, 1.dpToPx)
        button.strokeColor =
            ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(
                    if (dark) Color.WHITE else context.getResourceColor(R.attr.colorOutline),
                    if (dark) 64 else 108,
                ),
            )
        button.cornerRadius = cornerRadiusDp.dpToPx.toInt()
    }

    /**
     * Styles a library filter chip group container as a frosted glass capsule pill.
     */
    fun styleFilterTagGroup(group: View) {
        val context = group.context
        if (!isEnabled()) {
            group.setBackgroundResource(R.drawable.round_textview_border)
            return
        }
        group.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 99f,
                fillAlpha = if (isDarkSurface(context)) 156 else 196,
                strokeAlpha = if (isDarkSurface(context)) 72 else 118,
            )
        group.clipToOutline = true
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
        val dark = isDarkSurface(context)
        val frosted = frostedBaseColor(context)
        button.backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(frosted, if (dark) 208 else 224))
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.35f)
            }
        button.strokeWidth = maxOf(1, 1.dpToPx)
        button.strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(borderBase, if (dark) 66 else 118))
        button.cornerRadius = 26.dpToPx
        button.elevation = 3f.dpToPx
    }

    /**
     * Styles the main bottom navigation bar as a crisp floating Liquid Glass pill dock when enabled,
     * with high frost opacity so underlying text does not ghost harshly through the nav labels.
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

        val dark = isDarkSurface(context)
        bottomNav.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 30f,
                fillAlpha = if (dark) 232 else 238,
                strokeAlpha = if (dark) 92 else 148,
            )
        bottomNav.elevation = 12f.dpToPx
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
     * Styles the tablet navigation rail with a crisp frosted Liquid Glass finish.
     */
    fun styleSideNav(sideNav: NavigationRailView) {
        val context = sideNav.context
        if (!isEnabled()) {
            sideNav.setBackgroundColor(baseSurfaceColor(context))
            sideNav.elevation = 0f
            return
        }
        val dark = isDarkSurface(context)
        sideNav.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 0f,
                topRightDp = 28f,
                bottomRightDp = 28f,
                fillAlpha = if (dark) 222 else 234,
                strokeAlpha = if (dark) 78 else 128,
            )
        sideNav.elevation = 8f.dpToPx
    }

    /**
     * Applies frosted glass styling to a Dialog window (rounded corners + translucent glass panel).
     */
    fun styleDialogWindow(window: Window?) {
        window ?: return
        if (!isEnabled()) return
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.decorView.background =
            createGlassDrawable(
                context = window.context,
                cornerRadiusDp = 26f,
                fillAlpha = if (isDarkSurface(window.context)) 228 else 240,
                strokeAlpha = if (isDarkSurface(window.context)) 82 else 138,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundBlurRadius(24)
        }
    }

    /**
     * Applies a real Android 12+ (`API 31+`) Gaussian backdrop blur strictly to pure background
     * overlay views (never views containing text).
     */
    fun applyBackdropBlur(
        view: View,
        radiusPx: Float = 20f,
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
