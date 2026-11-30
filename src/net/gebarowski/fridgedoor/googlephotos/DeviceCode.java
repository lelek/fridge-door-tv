package net.gebarowski.fridgedoor.googlephotos;

final class DeviceCode {
    final String deviceCode;
    final String userCode;
    final String verificationUrl;
    final long expiresAtMillis;
    final long pollIntervalMillis;

    DeviceCode(String deviceCode, String userCode, String verificationUrl, long expiresAtMillis, long pollIntervalMillis) {
        this.deviceCode = deviceCode;
        this.userCode = userCode;
        this.verificationUrl = verificationUrl;
        this.expiresAtMillis = expiresAtMillis;
        this.pollIntervalMillis = pollIntervalMillis;
    }

    boolean expired() {
        return System.currentTimeMillis() >= expiresAtMillis;
    }
}
