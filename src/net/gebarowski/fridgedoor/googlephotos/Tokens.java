package net.gebarowski.fridgedoor.googlephotos;

final class Tokens {
    final String accessToken;
    final String refreshToken;
    final long expiresAtMillis;

    Tokens(String accessToken, String refreshToken, long expiresAtMillis) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresAtMillis = expiresAtMillis;
    }
}
