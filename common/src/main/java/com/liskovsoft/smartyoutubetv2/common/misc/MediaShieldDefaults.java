package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MediaShieldPlayer;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;

/**
 * KMS TV : réglages de départ, appliqués une seule fois (nouvelle installation comme mise à jour),
 * seulement dans l'appli KMS TV (ressource ms_minimal_player). Ensuite tout reste modifiable dans les Réglages.
 * Appelé au démarrage, juste après l'initialisation des préférences (SplashPresenter).
 */
public final class MediaShieldDefaults {
    private static final String TAG = MediaShieldDefaults.class.getSimpleName();

    private MediaShieldDefaults() {
    }

    public static void apply(Context context) {
        if (context == null) {
            return;
        }

        AppPrefs prefs = AppPrefs.instance(context);

        try {
            // 3) Cacher les Shorts partout et les vidéos déjà vues (Accueil, Abonnements)
            if (MediaShieldPlayer.firstTime(prefs, "ms_hide_content_v1")) {
                MediaServiceData data = MediaServiceData.instance();
                data.setContentHidden(MediaServiceData.CONTENT_SHORTS_ALL, true);
                data.setContentHidden(MediaServiceData.CONTENT_WATCHED_HOME, true);
                data.setContentHidden(MediaServiceData.CONTENT_WATCHED_SUBSCRIPTIONS, true);
            }

            // 4) Vrais titres et vraies miniatures (DeArrow)
            if (MediaShieldPlayer.firstTime(prefs, "ms_dearrow_v1")) {
                MainUIData.instance(context).setUnlocalizedTitlesEnabled(false);
                DeArrowData deArrow = DeArrowData.instance(context);
                deArrow.setReplaceTitlesEnabled(true);
                deArrow.setReplaceThumbnailsEnabled(true);
            }

            // 5) Démarrage sur les Abonnements, menu réduit aux rubriques utiles
            if (MediaShieldPlayer.firstTime(prefs, "ms_sidebar_v1")) {
                SidebarService sidebar = SidebarService.instance(context);
                int[] keep = {MediaGroup.TYPE_HOME, MediaGroup.TYPE_SUBSCRIPTIONS, MediaGroup.TYPE_CHANNEL_UPLOADS,
                        MediaGroup.TYPE_USER_PLAYLISTS, MediaGroup.TYPE_HISTORY, MediaGroup.TYPE_SETTINGS};
                int[] hide = {MediaGroup.TYPE_SHORTS, MediaGroup.TYPE_TRENDING, MediaGroup.TYPE_KIDS_HOME, MediaGroup.TYPE_SPORTS,
                        MediaGroup.TYPE_LIVE, MediaGroup.TYPE_GAMING, MediaGroup.TYPE_NEWS, MediaGroup.TYPE_MUSIC,
                        MediaGroup.TYPE_MY_VIDEOS, MediaGroup.TYPE_NOTIFICATIONS, MediaGroup.TYPE_PLAYBACK_QUEUE,
                        MediaGroup.TYPE_BLOCKED_CHANNELS};
                for (int id : keep) {
                    sidebar.enableSection(id, true);
                }
                for (int id : hide) {
                    sidebar.enableSection(id, false);
                }
                sidebar.setBootSectionId(MediaGroup.TYPE_SUBSCRIPTIONS);
            }

            // 6) Image plus fluide : la télé s'adapte à la cadence de la vidéo (24, 25, 50 images/s)
            if (MediaShieldPlayer.firstTime(prefs, "ms_afr_v1")) {
                PlayerData playerData = PlayerData.instance(context);
                playerData.setAfrEnabled(true);
                playerData.persistNow();
            }
        } catch (Exception e) {
            Log.e(TAG, "KMS TV defaults: %s", e.getMessage());
        }
    }
}
