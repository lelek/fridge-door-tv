package net.gebarowski.fridgedoor.googlephotos;

import java.util.List;

final class MediaPage {
    final List<MediaItem> items;
    final String nextPageToken;

    MediaPage(List<MediaItem> items, String nextPageToken) {
        this.items = items;
        this.nextPageToken = nextPageToken;
    }
}
