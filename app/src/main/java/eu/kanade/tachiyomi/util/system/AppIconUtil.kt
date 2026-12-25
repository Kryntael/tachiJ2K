package eu.kanade.tachiyomi.util.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.kanade.tachiyomi.R

enum class AppIcon(
    val key: String,
    val aliasClassName: String,
    @StringRes val labelRes: Int,
    @DrawableRes val previewRes: Int,
) {
    DEFAULT(
        key = "default",
        aliasClassName = "eu.kanade.tachiyomi.MainActivityDefault",
        labelRes = R.string.app_icon_classic,
        previewRes = R.mipmap.ic_launcher,
    ),
    CYAN(
        key = "cyan",
        aliasClassName = "eu.kanade.tachiyomi.MainActivityCyan",
        labelRes = R.string.app_icon_cyan,
        previewRes = R.mipmap.ic_launcher_cyan,
    ),
    CRIMSON(
        key = "crimson",
        aliasClassName = "eu.kanade.tachiyomi.MainActivityCrimson",
        labelRes = R.string.app_icon_crimson,
        previewRes = R.mipmap.ic_launcher_crimson,
    ),
    MONO(
        key = "mono",
        aliasClassName = "eu.kanade.tachiyomi.MainActivityMono",
        labelRes = R.string.app_icon_mono,
        previewRes = R.mipmap.ic_launcher_mono,
    ),
    ;

    companion object {
        fun fromKey(key: String?): AppIcon = entries.firstOrNull { it.key == key } ?: DEFAULT

        /**
         * Switches the active launcher icon by enabling [selected]'s activity-alias first
         * and then disabling the other aliases so the launcher shortcut never briefly vanishes.
         */
        fun apply(
            context: Context,
            selected: AppIcon,
        ) {
            val pm = context.packageManager
            val pkg = context.packageName
            // Enable the target alias before disabling previous ones.
            pm.setComponentEnabledSetting(
                ComponentName(pkg, selected.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            for (icon in entries) {
                if (icon != selected) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, icon.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }
}
