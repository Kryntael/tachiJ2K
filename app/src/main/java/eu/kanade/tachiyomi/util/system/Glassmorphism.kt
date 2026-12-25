package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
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
 * Refined Dark Glassmorphism + Liquid Glass material helper.
 *
 * Preserves the dominant AMOLED black background and existing layout/navigation structure while
 * applying subtle smoked-charcoal translucent surfaces, delicate hairline specular borders, muted
 * blue/lavender active accents, and real Android 12+ backdrop blur where appropriate.
 * Automatically reverts to standard Material 3 surfaces when [PreferencesHelper.glassmorphismEnabled]
 * is turned off.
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
    private fun backgroundColor(context: Context): Int = context.getResourceColor(R.attr.background)

    private fun isDarkSurface(context: Context): Boolean =
        ColorUtils.calculateLuminance(backgroundColor(context)) < 0.45 || context.isInNightMode()

    /**
     * Deep smoked-charcoal / slate glass base color for dark & AMOLED themes, avoiding milky blue
     * washes so surfaces stay refined and cohesive against pure `#000000`.
     */
    @ColorInt
    private fun frostedBaseColor(
        context: Context,
        @ColorInt tintOverride: Int? = null,
    ): Int {
        val dark = isDarkSurface(context)
        val primary = primaryColor(context)
        return if (dark) {
            val charcoal = Color.rgb(18, 20, 26)
            val surface = tintOverride ?: baseSurfaceColor(context)
            val blended = ColorUtils.blendARGB(charcoal, surface, 0.16f)
            ColorUtils.blendARGB(blended, primary, 0.04f)
        } else {
            val surface = tintOverride ?: baseSurfaceColor(context)
            val lifted = ColorUtils.blendARGB(surface, Color.WHITE, 0.58f)
            ColorUtils.blendARGB(lifted, primary, 0.03f)
        }
    }

    /**
     * Muted blue/lavender accent blended with the active theme primary for calm active highlights.
     */
    @ColorInt
    private fun mutedAccentColor(context: Context): Int {
        val primary = primaryColor(context)
        val softLavender = Color.rgb(142, 154, 212)
        return ColorUtils.blendARGB(primary, softLavender, 0.28f)
    }

    /**
     * Builds a subtle, refined smoked-glass drawable:
     * 1. Delicate 1dp directional hairline border (soft specular catch-light on top-left edge)
     * 2. Translucent charcoal/slate body with very gentle vertical depth
     * 3. Whisper-soft upper reflection (never a heavy glossy plastic band)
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
        val accent = mutedAccentColor(context)
        val frosted = frostedBaseColor(context, tintOverride)

        val alpha = fillAlpha ?: if (dark) 216 else 226
        val topFill =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(frosted, Color.WHITE, if (dark) 0.045f else 0.35f),
                (alpha + 6).coerceAtMost(246),
            )
        val bottomFill =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(frosted, Color.BLACK, if (dark) 0.14f else 0.02f),
                alpha.coerceIn(0, 240),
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

        // Whisper-soft top reflection only — avoids the washed-out milky gradient look.
        val sheenDrawable =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(if (dark) 11 else 48, 255, 255, 255),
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

        val bAlpha = strokeAlpha ?: if (dark) 38 else 96
        val rimStart = ColorUtils.setAlphaComponent(Color.WHITE, bAlpha)
        val rimMid = ColorUtils.setAlphaComponent(Color.WHITE, (bAlpha * 0.28f).toInt())
        val rimEnd = ColorUtils.setAlphaComponent(accent, (bAlpha * 0.55f).toInt())

        val strokePx = maxOf(1, (0.85f).dpToPx.toInt())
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
     * Smoked slate-lavender glass pill for focused floating controls (e.g., category jumper).
     * High icon legibility with restrained lighting and a delicate hairline rim.
     */
    fun createTintedGlassDrawable(
        context: Context,
        cornerRadiusDp: Float = 24f,
        fillAlpha: Int? = null,
    ): Drawable {
        val dark = isDarkSurface(context)
        val accent = mutedAccentColor(context)
        val base =
            if (dark) {
                ColorUtils.blendARGB(Color.rgb(22, 24, 34), accent, 0.36f)
            } else {
                accent
            }
        val alpha = fillAlpha ?: if (dark) 216 else 212
        val topTint =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(base, Color.WHITE, if (dark) 0.05f else 0.16f),
                (alpha + 8).coerceAtMost(242),
            )
        val bottomTint =
            ColorUtils.setAlphaComponent(
                ColorUtils.blendARGB(base, Color.BLACK, if (dark) 0.16f else 0.06f),
                alpha.coerceIn(0, 236),
            )
        val strokePx = maxOf(1, (0.85f).dpToPx.toInt())
        val border =
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 56 else 130),
                    ColorUtils.setAlphaComponent(accent, if (dark) 36 else 80),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (dark) 18 else 72),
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
                intArrayOf(
                    Color.argb(if (dark) 14 else 48, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                ),
            ).apply { cornerRadius = cornerRadiusDp.dpToPx }

        return LayerDrawable(arrayOf(border, fill, sheen)).apply {
            setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
            setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
        }
    }

    /**
     * Preserves the dominant AMOLED black background (`#000000`) with zero hazy glow blobs.
     */
    fun createAmbientBackdrop(context: Context): Drawable = ColorDrawable(backgroundColor(context))

    /**
     * Computes a deep translucent smoked-glass fill color for chrome bars and search containers.
     */
    @ColorInt
    fun glassBarColor(
        context: Context,
        darkAlpha: Int = 216,
        lightAlpha: Int = 230,
        @ColorInt tintOverride: Int? = null,
    ): Int {
        val frosted = frostedBaseColor(context, tintOverride)
        val dark = isDarkSurface(context)
        return ColorUtils.setAlphaComponent(frosted, if (dark) darkAlpha else lightAlpha)
    }

    /**
     * Applies refined smoked-glass styling (or crisp solid fallback) to a [MaterialCardView].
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
        val dark = isDarkSurface(context)
        val frosted = frostedBaseColor(context)
        val alpha = fillAlpha ?: if (dark) 216 else 228
        card.setCardBackgroundColor(ColorUtils.setAlphaComponent(frosted, alpha))
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.35f)
            }
        card.strokeWidth = maxOf(1, (0.85f).dpToPx.toInt())
        card.strokeColor = ColorUtils.setAlphaComponent(borderBase, strokeAlpha ?: if (dark) 36 else 96)
        card.cardElevation = elevationDp.dpToPx
    }

    /**
     * Keeps library category headers compact and faithful to the original full-width layout
     * (never wrapping every category row into bulky floating cards or exposing `rearView`).
     */
    fun styleCategoryHeader(
        container: View,
        contentLayout: View,
    ) {
        val context = container.context
        container.setBackgroundColor(backgroundColor(context))
        contentLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = 0
            marginEnd = 0
            topMargin = 0
            bottomMargin = 0
        }
        contentLayout.setBackgroundResource(R.drawable.list_item_selector)
        contentLayout.elevation = 0f
    }

    /**
     * Styles the floating category jumper pill (`^ [tag] v`) as a compact muted slate-lavender
     * smoked-glass pill with crisp, legible icons.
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
        card.radius = 22f.dpToPx
        card.setCardBackgroundColor(Color.TRANSPARENT)
        card.strokeWidth = 0
        card.cardElevation = 8f.dpToPx
        group.background = createTintedGlassDrawable(context, cornerRadiusDp = 22f)
        val iconTint = ColorStateList.valueOf(Color.argb(242, 238, 240, 250))
        buttons.forEach { it.iconTint = iconTint }
    }

    /**
     * Styles a bottom sheet container with deep smoked-charcoal glass and a delicate top hairline.
     */
    fun styleBottomSheet(sheet: View) {
        val context = sheet.context
        if (!isEnabled()) {
            sheet.setBackgroundResource(R.drawable.bottom_sheet_rounded_background)
            return
        }
        val dark = isDarkSurface(context)
        sheet.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 0f,
                topLeftDp = 24f,
                topRightDp = 24f,
                fillAlpha = if (dark) 232 else 238,
                strokeAlpha = if (dark) 36 else 108,
            )
        sheet.elevation = 10f.dpToPx
        sheet.clipToOutline = true
    }

    /**
     * Styles a compact pill control inside a frosted sheet or bar.
     */
    fun styleGlassPill(
        view: View,
        cornerRadiusDp: Float = 99f,
    ) {
        val context = view.context
        if (!isEnabled()) return
        val dark = isDarkSurface(context)
        view.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = cornerRadiusDp,
                fillAlpha = if (dark) 168 else 198,
                strokeAlpha = if (dark) 40 else 96,
            )
    }

    /**
     * Styles a [MaterialButton] with dark charcoal glass fill and delicate rim while preserving
     * Material's built-in ripple, padding, and icon tinting.
     */
    fun styleGlassButton(
        button: MaterialButton,
        cornerRadiusDp: Float = 14f,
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
                ColorUtils.setAlphaComponent(frosted, if (dark) 156 else 198),
            )
        button.strokeWidth = maxOf(1, (0.85f).dpToPx.toInt())
        button.strokeColor =
            ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(
                    if (dark) Color.WHITE else context.getResourceColor(R.attr.colorOutline),
                    if (dark) 34 else 92,
                ),
            )
        button.cornerRadius = cornerRadiusDp.dpToPx.toInt()
    }

    /**
     * Styles a library filter chip group container as a sleek smoked-glass capsule pill.
     */
    fun styleFilterTagGroup(group: View) {
        val context = group.context
        if (!isEnabled()) {
            group.setBackgroundResource(R.drawable.round_textview_border)
            return
        }
        val dark = isDarkSurface(context)
        group.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 99f,
                fillAlpha = if (dark) 172 else 204,
                strokeAlpha = if (dark) 42 else 98,
            )
        group.clipToOutline = true
    }

    /**
     * Applies subtle smoked-glass styling to a Material icon button.
     */
    fun styleIconButton(button: MaterialButton) {
        val context = button.context
        if (!isEnabled()) {
            button.strokeWidth = 0
            return
        }
        val dark = isDarkSurface(context)
        val frosted = frostedBaseColor(context)
        button.backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(frosted, if (dark) 216 else 226))
        val borderBase =
            if (dark) {
                Color.WHITE
            } else {
                ColorUtils.blendARGB(Color.WHITE, context.getResourceColor(R.attr.colorOutline), 0.35f)
            }
        button.strokeWidth = maxOf(1, (0.85f).dpToPx.toInt())
        button.strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(borderBase, if (dark) 38 else 96))
        button.cornerRadius = 24.dpToPx
        button.elevation = 2f.dpToPx
    }

    /**
     * Styles the bottom navigation bar as a floating translucent smoked-glass pill dock with a
     * softly highlighted muted blue/lavender active tab indicator. Preserves all items and
     * auto-hide translation behavior.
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
        val accent = mutedAccentColor(context)
        bottomNav.background =
            createGlassDrawable(
                context = context,
                cornerRadiusDp = 28f,
                fillAlpha = if (dark) 212 else 234,
                strokeAlpha = if (dark) 44 else 112,
            )
        // Soft muted blue/lavender active tab indicator pill.
        bottomNav.itemActiveIndicatorColor =
            ColorStateList.valueOf(
                ColorUtils.setAlphaComponent(accent, if (dark) 62 else 46),
            )
        bottomNav.elevation = 10f.dpToPx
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
     * Styles the tablet navigation rail with matching dark charcoal smoked glass.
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
                topRightDp = 24f,
                bottomRightDp = 24f,
                fillAlpha = if (dark) 222 else 234,
                strokeAlpha = if (dark) 38 else 104,
            )
        sideNav.elevation = 8f.dpToPx
    }

    /**
     * Applies deep smoked-glass styling and Android 12+ background blur to a Dialog window.
     */
    fun styleDialogWindow(window: Window?) {
        window ?: return
        if (!isEnabled()) return
        val dark = isDarkSurface(window.context)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.decorView.background =
            createGlassDrawable(
                context = window.context,
                cornerRadiusDp = 24f,
                fillAlpha = if (dark) 232 else 240,
                strokeAlpha = if (dark) 42 else 112,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundBlurRadius(28)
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
