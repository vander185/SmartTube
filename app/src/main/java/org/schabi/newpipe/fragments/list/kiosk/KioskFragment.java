/*
 * SPDX-FileCopyrightText: 2017-2024 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.fragments.list.kiosk;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;

import com.evernote.android.state.State;

import org.schabi.newpipe.NewPipeDatabase;
import org.schabi.newpipe.R;
import org.schabi.newpipe.database.feed.model.FeedGroupEntity;
import org.schabi.newpipe.database.stream.StreamWithState;
import org.schabi.newpipe.database.stream.model.StreamEntity;
import org.schabi.newpipe.database.subscription.SubscriptionEntity;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskInfo;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.services.media_ccc.extractors.MediaCCCLiveStreamKiosk;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.fragments.list.BaseListInfoFragment;
import org.schabi.newpipe.local.subscription.SubscriptionManager;
import org.schabi.newpipe.util.ExtractorHelper;
import org.schabi.newpipe.util.KioskTranslator;
import org.schabi.newpipe.util.Localization;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.reactivex.rxjava3.core.Single;

public class KioskFragment extends BaseListInfoFragment<StreamInfoItem, KioskInfo> {
    @State
    String kioskId = "";
    String kioskTranslatedName;
    @State
    ContentCountry contentCountry;

    /*//////////////////////////////////////////////////////////////////////////
    // Views
    //////////////////////////////////////////////////////////////////////////*/

    public static KioskFragment getInstance(final int serviceId) throws ExtractionException {
        return getInstance(serviceId, NewPipe.getService(serviceId)
                .getKioskList().getDefaultKioskId());
    }

    public static KioskFragment getInstance(final int serviceId, final String kioskId)
            throws ExtractionException {
        final KioskFragment instance = new KioskFragment();
        final StreamingService service = NewPipe.getService(serviceId);
        final ListLinkHandlerFactory kioskLinkHandlerFactory = service.getKioskList()
                .getListLinkHandlerFactoryByType(kioskId);
        instance.setInitialData(serviceId,
                kioskLinkHandlerFactory.fromId(kioskId).getUrl(), kioskId);
        instance.kioskId = kioskId;
        return instance;
    }

    public KioskFragment() {
        super(UserAction.REQUESTED_KIOSK);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // LifeCycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        kioskTranslatedName = KioskTranslator.getTranslatedKioskName(kioskId, activity);
        name = kioskTranslatedName;
        contentCountry = Localization.getPreferredContentCountry(requireContext());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!Localization.getPreferredContentCountry(requireContext()).equals(contentCountry)) {
            reloadContent();
        }
        if (useAsFrontPage && activity != null) {
            try {
                setTitle(kioskTranslatedName);
            } catch (final Exception e) {
                showSnackBarError(new ErrorInfo(e, UserAction.UI_ERROR, "Setting kiosk title"));
            }
        }
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_kiosk, container, false);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Menu
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreateOptionsMenu(@NonNull final Menu menu,
                                    @NonNull final MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);
        final ActionBar supportActionBar = activity.getSupportActionBar();
        if (supportActionBar != null && useAsFrontPage) {
            supportActionBar.setDisplayHomeAsUpEnabled(false);
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Load and handle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public Single<KioskInfo> loadResult(final boolean forceReload) {
        contentCountry = Localization.getPreferredContentCountry(requireContext());
        if (!kmsIsLiveTab()) {
            return ExtractorHelper.getKioskInfo(serviceId, url, forceReload);
        }
        final Context appContext = requireContext().getApplicationContext();
        final int sid = serviceId;
        final String kioskUrl = url;
        // KMS : l'onglet « En direct » n'affiche que les directs des chaînes suivies.
        return ExtractorHelper.getKioskInfo(serviceId, url, forceReload).map(info -> {
            final Set<String> subscribed = kmsSubscribedChannels(appContext, sid);
            final List<StreamInfoItem> kept = new ArrayList<>();
            final Set<String> seen = new HashSet<>();
            // 1. directs du moment (page publique YouTube) venant de chaînes suivies
            kmsAddSubscribed(info.getRelatedItems(), subscribed, kept, seen);
            Page next = info.getNextPage();
            int extraPages = 0;
            while (!subscribed.isEmpty() && Page.isValid(next)
                    && extraPages < KMS_MAX_EXTRA_PAGES) {
                try {
                    final ListExtractor.InfoItemsPage<StreamInfoItem> more =
                            ExtractorHelper.getMoreKioskItems(sid, kioskUrl, next).blockingGet();
                    kmsAddSubscribed(more.getItems(), subscribed, kept, seen);
                    next = more.getNextPage();
                } catch (final Exception e) {
                    break;
                }
                extraPages++;
            }
            // 2. directs trouvés lors de la dernière mise à jour des abonnements
            kmsAddFeedLives(appContext, sid, kept, seen);
            info.setRelatedItems(kept);
            info.setNextPage(null);
            return info;
        });
    }

    @Override
    public Single<ListExtractor.InfoItemsPage<StreamInfoItem>> loadMoreItemsLogic() {
        if (!kmsIsLiveTab()) {
            return ExtractorHelper.getMoreKioskItems(serviceId, url, currentNextPage);
        }
        final Context appContext = requireContext().getApplicationContext();
        final int sid = serviceId;
        return ExtractorHelper.getMoreKioskItems(serviceId, url, currentNextPage).map(page -> {
            final List<StreamInfoItem> kept = new ArrayList<>();
            kmsAddSubscribed(page.getItems(), kmsSubscribedChannels(appContext, sid), kept,
                    new HashSet<>());
            return new ListExtractor.InfoItemsPage<>(kept, page.getNextPage(), page.getErrors());
        });
    }

    /*//////////////////////////////////////////////////////////////////////////
    // KMS : onglet « En direct » limité aux chaînes suivies
    //////////////////////////////////////////////////////////////////////////*/

    private static final String KMS_LIVE_KIOSK_ID = "live";
    private static final int KMS_MAX_EXTRA_PAGES = 4;
    private static final Pattern KMS_CHANNEL_ID = Pattern.compile("(UC[\\w-]{22})");

    private boolean kmsIsLiveTab() {
        return KMS_LIVE_KIOSK_ID.equals(kioskId)
                && serviceId == ServiceList.YouTube.getServiceId();
    }

    private static String kmsChannelKey(@Nullable final String channelUrl) {
        if (channelUrl == null) {
            return "";
        }
        final Matcher m = KMS_CHANNEL_ID.matcher(channelUrl);
        if (m.find()) {
            return m.group(1);
        }
        String key = channelUrl.trim().toLowerCase(Locale.ROOT);
        while (key.endsWith("/")) {
            key = key.substring(0, key.length() - 1);
        }
        return key.replaceFirst("^https?://(www\\.|m\\.)?", "");
    }

    private static Set<String> kmsSubscribedChannels(final Context context, final int sid) {
        final Set<String> keys = new HashSet<>();
        try {
            final List<SubscriptionEntity> subs =
                    new SubscriptionManager(context).subscriptions().blockingFirst();
            for (final SubscriptionEntity sub : subs) {
                if (sub.getServiceId() == sid) {
                    final String key = kmsChannelKey(sub.getUrl());
                    if (!key.isEmpty()) {
                        keys.add(key);
                    }
                }
            }
        } catch (final Exception ignored) {
            // abonnements illisibles : liste vide
        }
        return keys;
    }

    private static void kmsAddSubscribed(final List<StreamInfoItem> items,
                                         final Set<String> subscribed,
                                         final List<StreamInfoItem> kept,
                                         final Set<String> seen) {
        for (final StreamInfoItem item : items) {
            if (subscribed.contains(kmsChannelKey(item.getUploaderUrl()))
                    && seen.add(item.getUrl())) {
                kept.add(item);
            }
        }
    }

    private static void kmsAddFeedLives(final Context context, final int sid,
                                        final List<StreamInfoItem> kept,
                                        final Set<String> seen) {
        try {
            final List<StreamWithState> streams = NewPipeDatabase.getInstance(context).feedDAO()
                    .getStreams(FeedGroupEntity.GROUP_ALL_ID, true, true, null)
                    .blockingGet();
            if (streams == null) {
                return;
            }
            for (final StreamWithState s : streams) {
                final StreamEntity e = s.getStream();
                final StreamType type = e.getStreamType();
                if (e.getServiceId() == sid
                        && (type == StreamType.LIVE_STREAM || type == StreamType.AUDIO_LIVE_STREAM)
                        && seen.add(e.getUrl())) {
                    kept.add(e.toStreamInfoItem());
                }
            }
        } catch (final Exception ignored) {
            // flux des abonnements illisible : on garde seulement la page publique
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Contract
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void handleResult(@NonNull final KioskInfo result) {
        super.handleResult(result);

        name = kioskTranslatedName;
        setTitle(kioskTranslatedName);
    }

    @Override
    public void showEmptyState() {
        // show "no live streams" for live stream kiosk
        super.showEmptyState();
        if (kmsIsLiveTab()) {
            setEmptyStateMessage(R.string.no_live_streams);
        }
        if (MediaCCCLiveStreamKiosk.KIOSK_ID.equals(currentInfo.getId())
                && ServiceList.MediaCCC.getServiceId() == currentInfo.getServiceId()) {
            setEmptyStateMessage(R.string.no_live_streams);
        }
    }
}
