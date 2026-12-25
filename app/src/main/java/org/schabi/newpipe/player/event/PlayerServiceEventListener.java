package org.schabi.newpipe.player.event;

import com.google.android.exoplayer2.PlaybackException;

public interface PlayerServiceEventListener extends PlayerEventListener {
    void onViewCreated();

    void onFullscreenStateChanged(boolean fullscreen);

    void onScreenRotationButtonClicked();

    void onMoreOptionsLongClicked();

    void onPlayerError(PlaybackException error, boolean isCatchableException);

    void hideSystemUiIfNeeded();

    /** KMS : la page de la vidéo est ouverte en grand (ni réduite, ni fermée, ni en train de l'être). */
    boolean kmsIsPageOpen();
}
