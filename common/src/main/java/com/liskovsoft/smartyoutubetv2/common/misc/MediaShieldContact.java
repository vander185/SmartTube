package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;

import java.util.ArrayList;
import java.util.List;

/** KMS TV : éditeur et contact, dans Réglages → À propos. */
public final class MediaShieldContact {
    private static final String[] INFOS = {"Ahmed El Farissi", "www.kmsgen.com", "contact@kmsgen.com"};

    private MediaShieldContact() {
    }

    public static void append(AppDialogPresenter dialog) {
        List<OptionItem> items = new ArrayList<>();
        for (String info : INFOS) {
            items.add(UiOptionItem.from(info));
        }
        dialog.appendStringsCategory("Contact", items);
    }
}
