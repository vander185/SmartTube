package com.liskovsoft.smartyoutubetv2.tv.ui.playback.actions;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * KMS TV : bouton « Favoris » du lecteur (étoile).
 * La vidéo est ajoutée à la liste YouTube « À regarder plus tard » (compte YouTube connecté).
 */
public class FavoriteAction extends TwoStateAction {
    public FavoriteAction(Context context) {
        super(context, R.id.action_favorite, R.drawable.action_favorite, false);

        String[] labels = new String[2];
        // Note, labels denote the action taken when clicked
        labels[INDEX_OFF] = context.getString(R.string.ms_favorite_add);
        labels[INDEX_ON] = context.getString(R.string.ms_favorite_remove);
        setLabels(labels);
    }
}
