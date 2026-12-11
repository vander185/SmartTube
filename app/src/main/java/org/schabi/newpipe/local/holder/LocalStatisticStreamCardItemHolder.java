package org.schabi.newpipe.local.holder;

import android.view.ViewGroup;

import org.schabi.newpipe.R;
import org.schabi.newpipe.database.LocalItem;
import org.schabi.newpipe.database.stream.StreamStatisticsEntry;
import org.schabi.newpipe.database.stream.model.StreamEntity;
import org.schabi.newpipe.kms.KmsCard;
import org.schabi.newpipe.local.LocalItemBuilder;
import org.schabi.newpipe.local.history.HistoryRecordManager;

import java.time.format.DateTimeFormatter;

public class LocalStatisticStreamCardItemHolder extends LocalStatisticStreamItemHolder {
    public LocalStatisticStreamCardItemHolder(final LocalItemBuilder infoItemBuilder,
                                              final ViewGroup parent) {
        super(infoItemBuilder, R.layout.list_stream_card_item, parent);
    }

    @Override
    public void updateFromItem(final LocalItem localItem,
                               final HistoryRecordManager historyRecordManager,
                               final DateTimeFormatter dateTimeFormatter) {
        super.updateFromItem(localItem, historyRecordManager, dateTimeFormatter);
        if (localItem instanceof StreamStatisticsEntry) {
            // KMS : avatar de la chaîne, séparateur, bouton ⋮ (style YouTube)
            final StreamEntity stream = ((StreamStatisticsEntry) localItem).getStreamEntity();
            KmsCard.bind(itemView, stream.getUploader(), stream.getUploaderUrl());
        }
    }
}
