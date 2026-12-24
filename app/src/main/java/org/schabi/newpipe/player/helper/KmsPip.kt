package org.schabi.newpipe.player.helper

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlin.math.roundToInt
import org.schabi.newpipe.R
import org.schabi.newpipe.util.DeviceUtils

/**
 * KMS : la vidéo continue dans une petite fenêtre quand on quitte l'appli, comme YouTube Premium.
 *
 * C'est la fenêtre « picture-in-picture » d'Android (Android 8 et plus) : elle ne demande aucune
 * autorisation, et le téléphone s'occupe de la déplacer, de l'agrandir et de la fermer.
 */
object KmsPip {
    private const val DEFAULT_DONE_KEY = "kms_pip_default_done"

    // Android refuse les fenêtres plus allongées que 2,39 pour 1
    private const val MAX_RATIO = 2.39f

    @JvmStatic
    fun isSupported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            !DeviceUtils.isTv(context)

    /** Réglage « En quittant l'appli » sur « Petite fenêtre flottante » */
    @JvmStatic
    fun isEnabled(context: Context): Boolean =
        isSupported(context) && PreferenceManager.getDefaultSharedPreferences(context)
            .getString(context.getString(R.string.minimize_on_exit_key), null) ==
            context.getString(R.string.minimize_on_exit_popup_key)

    /**
     * La petite fenêtre devient le choix de départ, aussi pour les applis déjà installées (une seule
     * fois : le choix fait ensuite dans les réglages est respecté, et « Aucune » n'est pas touché).
     */
    @JvmStatic
    fun setDefaultOnce(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(DEFAULT_DONE_KEY, false) || !isSupported(context)) {
            return
        }
        val key = context.getString(R.string.minimize_on_exit_key)
        val none = context.getString(R.string.minimize_on_exit_none_key)
        prefs.edit {
            if (prefs.getString(key, null) != none) {
                putString(key, context.getString(R.string.minimize_on_exit_popup_key))
            }
            putBoolean(DEFAULT_DONE_KEY, true)
        }
    }

    /**
     * @param width  largeur de l'image (sert seulement à connaître la forme de la fenêtre)
     * @param height hauteur de l'image
     * @param from   endroit de l'écran où se trouve l'image : la fenêtre part de là
     * @param auto   quitter l'appli ouvre la fenêtre tout seul (Android 12 et plus)
     */
    @JvmStatic
    @RequiresApi(Build.VERSION_CODES.O)
    fun params(width: Int, height: Int, from: Rect?, auto: Boolean): PictureInPictureParams {
        val ratio = (width.toFloat() / height).coerceIn(1.01f / MAX_RATIO, MAX_RATIO * 0.99f)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).roundToInt(), 1000))
        if (from != null && !from.isEmpty) {
            builder.setSourceRectHint(from)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(auto)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }
}
