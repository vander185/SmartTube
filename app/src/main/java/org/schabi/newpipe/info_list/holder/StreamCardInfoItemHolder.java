package org.schabi.newpipe.info_list.holder;

import android.view.ViewGroup;

import org.schabi.newpipe.R;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.info_list.InfoItemBuilder;
import org.schabi.newpipe.kms.KmsCard;
import org.schabi.newpipe.local.history.HistoryRecordManager;

/**
 * Card layout for stream.
 */
public class StreamCardInfoItemHolder extends StreamInfoItemHolder {

    public StreamCardInfoItemHolder(final InfoItemBuilder infoItemBuilder, final ViewGroup parent) {
        super(infoItemBuilder, R.layout.list_stream_card_item, parent);
    }

    @Override
    public void updateFromItem(final InfoItem infoItem,
                               final HistoryRecordManager historyRecordManager) {
        super.updateFromItem(infoItem, historyRecordManager);
        if (infoItem instanceof StreamInfoItem) {
            final StreamInfoItem item = (StreamInfoItem) infoItem;
            // KMS : avatar de la chaîne, séparateur, bouton ⋮ (style YouTube)
            KmsCard.bind(itemView, item.getUploaderName(), item.getUploaderUrl(),
                    item.getUploaderAvatars());
        }
    }
}
