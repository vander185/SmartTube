package org.schabi.newpipe.player.resolver;

import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.offline.StreamKey;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.source.hls.playlist.DefaultHlsPlaylistParserFactory;
import com.google.android.exoplayer2.source.hls.playlist.HlsMediaPlaylist;
import com.google.android.exoplayer2.source.hls.playlist.HlsMultivariantPlaylist;
import com.google.android.exoplayer2.source.hls.playlist.HlsPlaylist;
import com.google.android.exoplayer2.source.hls.playlist.HlsPlaylistParserFactory;
import com.google.android.exoplayer2.upstream.ParsingLoadable;

import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.VideoStream;
import org.schabi.newpipe.player.helper.PlayerDataSource;
import org.schabi.newpipe.player.mediaitem.MediaItemTag;
import org.schabi.newpipe.util.StreamTypeUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * KMS : lecture des vidéos YouTube en HLS.
 *
 * <p>Depuis l'automne 2026, YouTube coupe les fichiers classiques (erreur 403) après le premier
 * mégaoctet pour une partie des appareils : la vidéo s'arrête au bout de quelques secondes. La même
 * vidéo en HLS (petits morceaux de quelques secondes) n'est pas coupée. On lit donc en HLS quand il
 * existe ; s'il échoue, on revient au fichier classique pour cette vidéo.</p>
 */
public final class KmsHls {
    private static final String TAG = "KmsHls";
    private static final int LOWEST = 1;

    /** Vidéos dont la version HLS n'a pas marché */
    private static final Set<String> FAILED = Collections.synchronizedSet(new HashSet<>());

    private KmsHls() {
    }

    /** Cette vidéo est (ou serait) lue en HLS */
    public static boolean isUsedFor(@NonNull final StreamInfo info) {
        return info.getServiceId() == ServiceList.YouTube.getServiceId()
                && !StreamTypeUtil.isLiveStream(info.getStreamType())
                && info.getHlsUrl() != null && !info.getHlsUrl().isEmpty()
                && !FAILED.contains(info.getUrl());
    }

    /**
     * À appeler après une erreur de lecture.
     *
     * @return true si la vidéo peut être relancée avec le fichier classique
     */
    public static boolean fallBack(@NonNull final StreamInfo info) {
        if (!isUsedFor(info)) {
            return false;
        }
        Log.w(TAG, "HLS failed, using the classic streams for " + info.getUrl());
        FAILED.add(info.getUrl());
        return true;
    }

    @Nullable
    static MediaSource videoSource(@NonNull final PlayerDataSource dataSource,
                                   @NonNull final StreamInfo info,
                                   @Nullable final VideoStream video,
                                   @Nullable final MediaItemTag tag) {
        return isUsedFor(info) ? build(dataSource, info, sizeOf(video), tag) : null;
    }

    /** Son seul : la plus petite image, qui n'est de toute façon pas affichée */
    @Nullable
    static MediaSource audioSource(@NonNull final PlayerDataSource dataSource,
                                   @NonNull final StreamInfo info,
                                   @Nullable final MediaItemTag tag) {
        return isUsedFor(info) ? build(dataSource, info, LOWEST, tag) : null;
    }

    private static MediaSource build(final PlayerDataSource dataSource, final StreamInfo info,
                                     final int size, final MediaItemTag tag) {
        return new HlsMediaSource.Factory(dataSource.getYoutubeHlsDataSourceFactory())
                .setPlaylistParserFactory(new SizeParserFactory(size))
                .createMediaSource(new MediaItem.Builder()
                        .setTag(tag)
                        .setUri(Uri.parse(info.getHlsUrl()))
                        .build());
    }

    /** « 1080p60 » donne 1080 ; 0 = pas de limite */
    private static int sizeOf(@Nullable final VideoStream video) {
        if (video == null) {
            return 0;
        }
        final String digits = video.getResolution().replaceAll("p.*$", "").replaceAll("\\D", "");
        try {
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        } catch (final NumberFormatException e) {
            return 0;
        }
    }

    /** Ne garde, dans la liste des qualités HLS, que celle choisie dans le lecteur */
    private static final class SizeParserFactory implements HlsPlaylistParserFactory {
        private final HlsPlaylistParserFactory base = new DefaultHlsPlaylistParserFactory();
        private final int size;

        private SizeParserFactory(final int size) {
            this.size = size;
        }

        @NonNull
        @Override
        public ParsingLoadable.Parser<HlsPlaylist> createPlaylistParser() {
            final ParsingLoadable.Parser<HlsPlaylist> parser = base.createPlaylistParser();
            return (uri, input) -> {
                final HlsPlaylist playlist = parser.parse(uri, input);
                return playlist instanceof HlsMultivariantPlaylist
                        ? keepSize((HlsMultivariantPlaylist) playlist, size) : playlist;
            };
        }

        @NonNull
        @Override
        public ParsingLoadable.Parser<HlsPlaylist> createPlaylistParser(
                @NonNull final HlsMultivariantPlaylist multivariantPlaylist,
                @Nullable final HlsMediaPlaylist previousMediaPlaylist) {
            return base.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist);
        }
    }

    private static HlsPlaylist keepSize(final HlsMultivariantPlaylist playlist, final int size) {
        if (size <= 0) {
            return playlist;
        }
        // la plus grande qualité qui ne dépasse pas celle demandée, sinon la plus petite
        int best = 0;
        int smallest = Integer.MAX_VALUE;
        for (final HlsMultivariantPlaylist.Variant variant : playlist.variants) {
            final int s = shortSide(variant);
            if (s <= 0) {
                continue;
            }
            smallest = Math.min(smallest, s);
            if (s <= size) {
                best = Math.max(best, s);
            }
        }
        if (smallest == Integer.MAX_VALUE) {
            return playlist;
        }
        final int kept = best > 0 ? best : smallest;

        final List<StreamKey> keys = new ArrayList<>();
        for (int i = 0; i < playlist.variants.size(); i++) {
            if (shortSide(playlist.variants.get(i)) == kept) {
                keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_VARIANT, i));
            }
        }
        for (int i = 0; i < playlist.audios.size(); i++) {
            keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_AUDIO, i));
        }
        return playlist.copy(keys);
    }

    private static int shortSide(final HlsMultivariantPlaylist.Variant variant) {
        return Math.min(variant.format.width, variant.format.height);
    }
}
