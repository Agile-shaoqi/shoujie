package com.shoujie.app;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Locale;
import java.util.Set;

/**
 * Pure update policy shared by the Android updater and JVM logic tests.
 *
 * <p>Keep this class free of Android APIs so it can run in the normal JVM
 * test harness.</p>
 */
public final class UpdatePolicy {
    public static final long CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    public static final long RETRY_BASE_MS = 15L * 60L * 1000L;
    public static final long RETRY_MAX_MS = 60L * 60L * 1000L;
    public static final int MAX_REDIRECTS = 6;
    public static final int MAX_MANIFEST_BYTES = 256 * 1024;
    public static final long MAX_APK_BYTES = 200L * 1024L * 1024L;

    private UpdatePolicy() {
    }

    /** A remote package is installable only when its versionCode is strictly newer. */
    public static boolean isNewerVersion(int remoteCode, int currentCode) {
        return remoteCode > currentCode && remoteCode > 0;
    }

    /** The downloaded APK must carry exactly the same non-empty signer set as the installed app. */
    public static boolean sameSigners(Set<String> archive, Set<String> installed) {
        return archive != null && installed != null
                && !archive.isEmpty() && archive.equals(installed);
    }

    /**
     * Automatic checks wait for a successful check first; after failures they
     * retry after 15, 30, 60 (capped) minutes instead of treating the attempt as
     * a successful daily check.
     */
    public static boolean shouldAutoCheck(long now, long lastSuccess, long retryAfter) {
        if (lastSuccess > 0L && now >= lastSuccess
                && now - lastSuccess < CHECK_INTERVAL_MS) {
            return false;
        }
        return retryAfter <= 0L || now >= retryAfter;
    }

    /** Failure backoff: 15 minutes, 30 minutes, then 60 minutes for every later failure. */
    public static long retryDelayMs(int failures) {
        if (failures <= 1) return RETRY_BASE_MS;
        if (failures == 2) return RETRY_BASE_MS * 2L;
        return RETRY_MAX_MS;
    }

    /**
     * Validate the fields of an already-parsed manifest. Returns null when the
     * manifest is complete and safe to use, otherwise a stable error code.
     */
    public static String manifestError(int versionCode, String versionName, String apkUrl,
                                       String sha256, long sizeBytes) {
        if (versionCode <= 0) return "versionCode";
        if (versionName == null || versionName.trim().isEmpty()) return "versionName";
        if (!isAllowedDownloadUrl(apkUrl)) return "apkUrl";
        if (!isValidSha256(sha256)) return "sha256";
        if (sizeBytes <= 0L || sizeBytes > MAX_APK_BYTES) return "sizeBytes";
        return null;
    }

    public static boolean isValidSha256(String value) {
        if (value == null) return false;
        String text = value.trim();
        return text.length() == 64 && text.matches("[0-9a-fA-F]{64}");
    }

    public static boolean sha256Matches(String expected, String actual) {
        if (!isValidSha256(expected) || !isValidSha256(actual)) return false;
        return expected.trim().equalsIgnoreCase(actual.trim());
    }

    /**
     * Downloads and every redirect target must stay on HTTPS GitHub hosts.
     * releases/latest on github.com redirects to either objects.githubusercontent.com
     * or release-assets.githubusercontent.com, depending on the release.
     */
    public static boolean isAllowedDownloadUrl(String value) {
        if (value == null) return false;
        try {
            URL url = new URL(value.trim());
            String host = url.getHost();
            if (!"https".equalsIgnoreCase(url.getProtocol())) return false;
            if (url.getUserInfo() != null) return false;
            if (url.getPort() != -1 && url.getPort() != 443) return false;
            if (host == null || host.isEmpty()) return false;
            host = host.toLowerCase(Locale.US);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            return host.equals("github.com")
                    || host.equals("api.github.com")
                    || host.endsWith(".githubusercontent.com");
        } catch (MalformedURLException e) {
            return false;
        }
    }

    /**
     * Resolve one redirect Location against the current URL and enforce the
     * same HTTPS/host allow-list. Relative GitHub redirects remain allowed;
     * protocol-relative and plain-HTTP downgrades are rejected.
     */
    public static String resolveRedirect(String currentUrl, String location) {
        if (location == null || location.trim().isEmpty()) {
            throw new IllegalArgumentException("empty redirect");
        }
        try {
            URL base = new URL(currentUrl);
            URL next = new URL(base, location.trim());
            String resolved = next.toString();
            if (!isAllowedDownloadUrl(resolved)) {
                throw new IllegalArgumentException("untrusted redirect");
            }
            return resolved;
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("malformed redirect");
        }
    }

    /**
     * Content-Length is optional on chunked responses. When present it must
     * equal the manifest size; -1 means unknown and is accepted.
     */
    public static boolean downloadLengthMatches(long expectedSize, long contentLength) {
        if (expectedSize <= 0L || expectedSize > MAX_APK_BYTES) return false;
        return contentLength == -1L || contentLength == expectedSize;
    }

    /** True when writing the next chunk would pass the manifest size (overflow-safe). */
    public static boolean wouldExceed(long expectedSize, long received, long nextChunk) {
        if (expectedSize <= 0L || expectedSize > MAX_APK_BYTES) return true;
        if (nextChunk <= 0L) return false;
        if (received < 0L || received > expectedSize) return true;
        return nextChunk > expectedSize - received;
    }

    /** Average download speed for the status line; 0 until both values are usable. */
    public static long bytesPerSecond(long received, long elapsedMs) {
        if (received <= 0L || elapsedMs <= 0L) return 0L;
        double speed = received * 1000.0 / elapsedMs;
        if (speed >= (double) Long.MAX_VALUE) return Long.MAX_VALUE;
        return (long) speed;
    }

    /**
     * Whole seconds still needed, rounded up so the UI never shows 0 while bytes
     * remain. Returns -1 when speed is not yet known or inputs are invalid.
     */
    public static long etaSeconds(long total, long received, long bps) {
        if (total <= 0L || total > MAX_APK_BYTES || received < 0L || received > total) return -1L;
        long remaining = total - received;
        if (remaining == 0L) return 0L;
        if (bps <= 0L) return -1L;
        double seconds = remaining / (double) bps;
        if (seconds >= (double) Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(1L, (long) Math.ceil(seconds));
    }
}
