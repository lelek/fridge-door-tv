package net.gebarowski.fridgedoor.googlephotos;

import java.io.IOException;

final class AccessTokens {
    private static final long REFRESH_MARGIN_MS = 60_000;

    private final AccountStore store;
    private final OAuthClient oauth;

    AccessTokens(AccountStore store, OAuthClient oauth) {
        this.store = store;
        this.oauth = oauth;
    }

    String current() throws IOException {
        if (System.currentTimeMillis() < store.accessExpiresAt() - REFRESH_MARGIN_MS) return store.accessToken();
        store.saveTokens(oauth.refresh(store.refreshToken()));
        return store.accessToken();
    }
}
