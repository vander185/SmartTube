package org.schabi.newpipe.util

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R

/** KMS : couleurs choisies dans Paramètres > Personnaliser, posées par-dessus le thème de l'appli. */
object KmsTheme {
    private const val PREF_ACCENT = "kms_accent_color"
    private const val PREF_BACKGROUND = "kms_background_color"
    const val BACKGROUND_LIGHT = "light"

    class Accent(
        val key: String,
        @StringRes val nameRes: Int,
        @ColorRes val darkColor: Int,
        @ColorRes val lightColor: Int,
        @StyleRes val darkStyle: Int,
        @StyleRes val lightStyle: Int
    )

    /** style 0 : rien à changer (bleu nuit = couleurs d'origine de KMS ; clair = thème clair) */
    class Background(
        val key: String,
        @StringRes val nameRes: Int,
        @ColorRes val color: Int,
        @StyleRes val style: Int
    )

    val ACCENTS = listOf(
        Accent("turquoise", R.string.kms_color_turquoise, R.color.kms_accent_turquoise, R.color.kms_accent_turquoise_light, R.style.KmsAccentDarkTurquoise, R.style.KmsAccentLightTurquoise),
        Accent("vivid", R.string.kms_color_vivid, R.color.kms_accent_vivid, R.color.kms_accent_vivid_light, R.style.KmsAccentDarkVivid, R.style.KmsAccentLightVivid),
        Accent("blue", R.string.kms_color_blue, R.color.kms_accent_blue, R.color.kms_accent_blue_light, R.style.KmsAccentDarkBlue, R.style.KmsAccentLightBlue),
        Accent("green", R.string.kms_color_green, R.color.kms_accent_green, R.color.kms_accent_green_light, R.style.KmsAccentDarkGreen, R.style.KmsAccentLightGreen),
        Accent("gold", R.string.kms_color_gold, R.color.kms_accent_gold, R.color.kms_accent_gold_light, R.style.KmsAccentDarkGold, R.style.KmsAccentLightGold),
        Accent("orange", R.string.kms_color_orange, R.color.kms_accent_orange, R.color.kms_accent_orange_light, R.style.KmsAccentDarkOrange, R.style.KmsAccentLightOrange),
        Accent("red", R.string.kms_color_red, R.color.kms_accent_red, R.color.kms_accent_red_light, R.style.KmsAccentDarkRed, R.style.KmsAccentLightRed),
        Accent("pink", R.string.kms_color_pink, R.color.kms_accent_pink, R.color.kms_accent_pink_light, R.style.KmsAccentDarkPink, R.style.KmsAccentLightPink),
        Accent("violet", R.string.kms_color_violet, R.color.kms_accent_violet, R.color.kms_accent_violet_light, R.style.KmsAccentDarkViolet, R.style.KmsAccentLightViolet)
    )

    val BACKGROUNDS = listOf(
        Background("navy", R.string.kms_bg_name_navy, R.color.kms_navy, 0),
        Background("black", R.string.kms_bg_name_black, R.color.kms_bg_black, R.style.KmsBackgroundBlack),
        Background("gray", R.string.kms_bg_name_gray, R.color.kms_bg_gray, R.style.KmsBackgroundGray),
        Background("royal", R.string.kms_bg_name_royal, R.color.kms_bg_royal, R.style.KmsBackgroundRoyal),
        Background("green", R.string.kms_bg_name_green, R.color.kms_bg_green, R.style.KmsBackgroundGreen),
        Background("violet", R.string.kms_bg_name_violet, R.color.kms_bg_violet, R.style.KmsBackgroundViolet),
        Background("burgundy", R.string.kms_bg_name_burgundy, R.color.kms_bg_burgundy, R.style.KmsBackgroundBurgundy),
        Background(BACKGROUND_LIGHT, R.string.kms_bg_name_light, R.color.light_background_color, 0)
    )

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    private fun chosenAccent(context: Context): Accent? =
        prefs(context).getString(PREF_ACCENT, null)?.let { key -> ACCENTS.firstOrNull { it.key == key } }

    private fun chosenBackground(context: Context): Background =
        prefs(context).getString(PREF_BACKGROUND, null)
            ?.let { key -> BACKGROUNDS.firstOrNull { it.key == key } } ?: BACKGROUNDS[0]

    @JvmStatic
    fun currentAccent(context: Context): Accent = chosenAccent(context) ?: ACCENTS[0]

    /** Fond affiché en ce moment, ou null si c'est le thème « Sombre » de la page Apparence. */
    @JvmStatic
    fun currentBackground(context: Context): Background? = when {
        ThemeHelper.isLightThemeSelected(context) -> BACKGROUNDS.last()
        ThemeHelper.getThemeForService(context, -1) == R.style.BlackTheme -> chosenBackground(context)
        else -> null
    }

    /** À appeler juste après setTheme(). */
    @JvmStatic
    fun apply(context: Context) {
        val accent = chosenAccent(context)
        if (ThemeHelper.isLightThemeSelected(context)) {
            accent?.let { context.theme.applyStyle(it.lightStyle, true) }
            return
        }
        currentBackground(context)?.style?.takeIf { it != 0 }
            ?.let { context.theme.applyStyle(it, true) }
        accent?.let { context.theme.applyStyle(it.darkStyle, true) }
    }

    /** Couleur principale pour le lecteur vidéo, qui est toujours sur fond noir. */
    @JvmStatic
    @ColorInt
    fun playerAccent(context: Context): Int =
        ContextCompat.getColor(context, currentAccent(context).darkColor)

    @JvmStatic
    fun setAccent(context: Context, key: String) {
        prefs(context).edit {
            putString(PREF_ACCENT, key)
            putBoolean(KEY_THEME_CHANGE, true)
        }
    }

    @JvmStatic
    fun setBackground(context: Context, key: String) {
        val themeKey = context.getString(
            if (key == BACKGROUND_LIGHT) R.string.light_theme_key else R.string.black_theme_key
        )
        prefs(context).edit {
            if (key != BACKGROUND_LIGHT) putString(PREF_BACKGROUND, key)
            putString(context.getString(R.string.theme_key), themeKey)
            putBoolean(KEY_THEME_CHANGE, true)
        }
        ThemeHelper.setDayNightMode(context, themeKey)
    }

    @JvmStatic
    fun reset(context: Context) {
        prefs(context).edit { remove(PREF_ACCENT) }
        setBackground(context, BACKGROUNDS[0].key)
    }
}
