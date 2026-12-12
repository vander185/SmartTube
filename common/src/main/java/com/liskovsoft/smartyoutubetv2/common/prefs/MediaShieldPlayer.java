package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.R;

/**
 * Media Shield TV : lecteur simple et épuré, comme celui de YouTube.
 * Seulement dans l'appli Media Shield (ressource ms_minimal_player = true dans smarttubetv/src/stshield).
 * Appliqué une seule fois (nouvelle installation comme mise à jour) ; ensuite tout reste réglable
 * dans Réglages → Lecteur → Boutons du lecteur.
 */
public final class MediaShieldPlayer {
    /** Chaîne de la vidéo, ajouter à une playlist, playlist en cours (liste de lecture) */
    static final int CHANNEL_AND_PLAYLISTS = PlayerTweaksData.PLAYER_BUTTON_OPEN_CHANNEL |
            PlayerTweaksData.PLAYER_BUTTON_ADD_TO_PLAYLIST | PlayerTweaksData.PLAYER_BUTTON_PLAYBACK_QUEUE;

    /** Lecture/pause, précédente, suivante, qualité, j'aime, je n'aime pas, sous-titres + chaîne et playlists */
    static final int BUTTONS = PlayerTweaksData.PLAYER_BUTTON_PLAY_PAUSE | PlayerTweaksData.PLAYER_BUTTON_PREVIOUS |
            PlayerTweaksData.PLAYER_BUTTON_NEXT | PlayerTweaksData.PLAYER_BUTTON_HIGH_QUALITY |
            PlayerTweaksData.PLAYER_BUTTON_LIKE | PlayerTweaksData.PLAYER_BUTTON_DISLIKE |
            PlayerTweaksData.PLAYER_BUTTON_SUBTITLES | CHANNEL_AND_PLAYLISTS | PlayerTweaksData.PLAYER_BUTTON_FAVORITE |
            PlayerTweaksData.PLAYER_BUTTON_SUBSCRIBE;

    private MediaShieldPlayer() {
    }

    public static boolean isOn(AppPrefs prefs) {
        try {
            Context context = prefs.getContext();
            return context != null && context.getResources().getBoolean(R.bool.ms_minimal_player);
        } catch (Exception e) {
            return false;
        }
    }

    /** true la première fois seulement pour cette clé (puis false pour toujours) */
    public static boolean firstTime(AppPrefs prefs, String key) {
        if (!isOn(prefs) || prefs.getBoolean(key, false)) {
            return false;
        }
        prefs.putBoolean(key, true);
        return true;
    }
}