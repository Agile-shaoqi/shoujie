package com.shoujie.app;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class UpdatePolicyTest {
    private static int passed;
    private static final String HASH = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String APK = "https://github.com/someone/shoujie/releases/latest/download/shoujie.apk";

    public static void main(String[] args) {
        testVersions();
        testSigners();
        testAutoCheckAndBackoff();
        testManifest();
        testDownloadUrlsAndRedirects();
        testDownloadBounds();
        testDownloadTelemetry();
        System.out.println("UpdatePolicyTest passed: " + passed + " checks");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
    }

    private static void testVersions() {
        check(UpdatePolicy.isNewerVersion(305, 304), "newer version is installable");
        check(!UpdatePolicy.isNewerVersion(304, 304), "same version is not an update");
        check(!UpdatePolicy.isNewerVersion(303, 304), "older version is not an update");
        check(!UpdatePolicy.isNewerVersion(0, 0), "zero code is invalid");
        check(!UpdatePolicy.isNewerVersion(-1, 0), "negative code is invalid");
    }

    private static void testSigners() {
        Set<String> installed = new HashSet<>();
        installed.add(HASH);
        Set<String> same = new HashSet<>(installed);
        Set<String> different = Collections.singleton(HASH.substring(1) + "0");
        Set<String> empty = Collections.emptySet();
        check(UpdatePolicy.sameSigners(same, installed), "identical signer set accepted");
        check(!UpdatePolicy.sameSigners(different, installed), "different signer rejected");
        check(!UpdatePolicy.sameSigners(empty, installed), "missing APK signer rejected");
        check(!UpdatePolicy.sameSigners(installed, empty), "missing installed signer rejected");
        check(!UpdatePolicy.sameSigners(empty, empty), "two empty signer sets rejected");
        check(!UpdatePolicy.sameSigners(null, installed), "null signer set rejected");
        same.add(different.iterator().next());
        check(!UpdatePolicy.sameSigners(same, installed), "extra signer rejected");
    }

    private static void testAutoCheckAndBackoff() {
        long now = 1000000000L;
        long day = UpdatePolicy.CHECK_INTERVAL_MS;
        check(UpdatePolicy.shouldAutoCheck(now, 0L, 0L), "fresh install checks");
        check(!UpdatePolicy.shouldAutoCheck(now, now, 0L), "just succeeded does not check again");
        check(!UpdatePolicy.shouldAutoCheck(now + day - 1L, now, 0L), "daily interval respected");
        check(UpdatePolicy.shouldAutoCheck(now + day, now, 0L), "check at daily boundary");
        check(!UpdatePolicy.shouldAutoCheck(now + 1000L, 0L, now + 900000L), "failure waits for retry");
        check(UpdatePolicy.shouldAutoCheck(now + 900000L, 0L, now + 900000L), "retry at boundary");
        check(UpdatePolicy.shouldAutoCheck(now, 0L, now - 1L), "expired retry is allowed");
        check(UpdatePolicy.retryDelayMs(0) == 15L * 60L * 1000L, "first delay is 15m");
        check(UpdatePolicy.retryDelayMs(1) == 15L * 60L * 1000L, "first retry is 15m");
        check(UpdatePolicy.retryDelayMs(2) == 30L * 60L * 1000L, "second retry is 30m");
        check(UpdatePolicy.retryDelayMs(3) == 60L * 60L * 1000L, "third retry is 60m");
        check(UpdatePolicy.retryDelayMs(50) == 60L * 60L * 1000L, "retry caps at 60m");
    }

    private static void testManifest() {
        check(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH, 1000L) == null, "valid manifest");
        check("versionCode".equals(UpdatePolicy.manifestError(0, "3.1.2", APK, HASH, 1000L)), "zero code rejected");
        check("versionName".equals(UpdatePolicy.manifestError(305, " ", APK, HASH, 1000L)), "blank name rejected");
        check("apkUrl".equals(UpdatePolicy.manifestError(305, "3.1.2", "http://github.com/a.apk", HASH, 1000L)), "http manifest URL rejected");
        check("sha256".equals(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH.substring(1), 1000L)), "short sha rejected");
        check("sha256".equals(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH + "g", 1000L)), "non-hex sha rejected");
        check("sizeBytes".equals(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH, 0L)), "zero size rejected");
        check("sizeBytes".equals(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH, UpdatePolicy.MAX_APK_BYTES + 1L)), "oversized APK rejected");
        check(UpdatePolicy.manifestError(305, "3.1.2", APK, HASH, UpdatePolicy.MAX_APK_BYTES) == null, "max APK size accepted");
        check(UpdatePolicy.sha256Matches(HASH, HASH.toUpperCase()), "hash comparison ignores case");
        check(!UpdatePolicy.sha256Matches(HASH, HASH.substring(1) + "0"), "different hashes do not match");
        check(!UpdatePolicy.sha256Matches(HASH, "not-a-hash"), "invalid actual hash rejected");
    }

    private static void testDownloadUrlsAndRedirects() {
        check(UpdatePolicy.isAllowedDownloadUrl(APK), "github release URL allowed");
        check(UpdatePolicy.isAllowedDownloadUrl("https://objects.githubusercontent.com/release-assets/abc.apk?token=x"), "githubusercontent allowed");
        check(UpdatePolicy.isAllowedDownloadUrl("https://api.github.com/repos/a/b/releases/assets/1"), "api host allowed");
        check(UpdatePolicy.isAllowedDownloadUrl("https://GITHUB.COM./a.apk"), "uppercase/trailing dot host normalized");
        check(!UpdatePolicy.isAllowedDownloadUrl("http://github.com/a.apk"), "plain HTTP rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://github.com.evil.example/a.apk"), "lookalike suffix rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://notgithub.com/a.apk"), "other domain rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://github.com@evil.example/a.apk"), "userinfo trick rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://github.com:8443/a.apk"), "non-443 port rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://github.com:443/a.apk") == false, "explicit 443 allowed");
        check(!UpdatePolicy.isAllowedDownloadUrl("https://evil.example/a.apk"), "untrusted host rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl("file:///tmp/a.apk"), "file URL rejected");
        check(!UpdatePolicy.isAllowedDownloadUrl(null), "null URL rejected");
        String current = "https://github.com/someone/shoujie/releases/latest/download/shoujie.apk";
        String next = UpdatePolicy.resolveRedirect(current, "https://objects.githubusercontent.com/release-assets/abc");
        check(next.equals("https://objects.githubusercontent.com/release-assets/abc"), "approved absolute redirect accepted");
        check(UpdatePolicy.resolveRedirect("https://github.com/a/b", "/c/d.apk").equals("https://github.com/c/d.apk"), "same-host relative redirect accepted");
        check(rejectsRedirect(current, "http://github.com/a.apk"), "HTTPS downgrade redirect rejected");
        check(rejectsRedirect(current, "//evil.example/a.apk"), "protocol-relative evil redirect rejected");
        check(rejectsRedirect(current, "https://github.com.evil.example/a.apk"), "lookalike redirect rejected");
        check(rejectsRedirect(current, ""), "empty redirect rejected");
        check(rejectsRedirect(current, "http://[::1"), "malformed redirect rejected");
    }

    private static boolean rejectsRedirect(String current, String location) {
        try {
            UpdatePolicy.resolveRedirect(current, location);
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    private static void testDownloadBounds() {
        check(UpdatePolicy.downloadLengthMatches(100L, -1L), "missing Content-Length allowed");
        check(UpdatePolicy.downloadLengthMatches(100L, 100L), "matching Content-Length allowed");
        check(!UpdatePolicy.downloadLengthMatches(100L, 99L), "short Content-Length rejected");
        check(!UpdatePolicy.downloadLengthMatches(100L, 101L), "long Content-Length rejected");
        check(!UpdatePolicy.downloadLengthMatches(0L, 0L), "invalid expected size rejected");
        check(!UpdatePolicy.downloadLengthMatches(UpdatePolicy.MAX_APK_BYTES + 1L, -1L), "oversized expected size rejected");
        check(!UpdatePolicy.wouldExceed(100L, 90L, 10L), "exact remaining bytes accepted");
        check(UpdatePolicy.wouldExceed(100L, 90L, 11L), "one byte over limit rejected");
        check(UpdatePolicy.wouldExceed(100L, 100L, 1L), "extra byte after completion rejected");
        check(!UpdatePolicy.wouldExceed(100L, 100L, 0L), "zero-byte chunk accepted");
        check(UpdatePolicy.wouldExceed(100L, -1L, 1L), "negative already-read rejected");
        check(UpdatePolicy.wouldExceed(100L, 101L, 1L), "already over limit rejected");
        check(UpdatePolicy.wouldExceed(0L, 0L, 1L), "invalid expected rejected");
        check(UpdatePolicy.wouldExceed(UpdatePolicy.MAX_APK_BYTES, UpdatePolicy.MAX_APK_BYTES - 1L, Long.MAX_VALUE), "overflow-sized chunk rejected");
    }

    private static void testDownloadTelemetry() {
        check(UpdatePolicy.bytesPerSecond(0L, 1000L) == 0L, "speed unknown before first byte");
        check(UpdatePolicy.bytesPerSecond(1024L, 0L) == 0L, "speed unknown without elapsed time");
        check(UpdatePolicy.bytesPerSecond(-1L, 1000L) == 0L, "negative byte count ignored");
        check(UpdatePolicy.bytesPerSecond(2_000_000L, 1000L) == 2_000_000L, "speed uses bytes per second");
        check(UpdatePolicy.bytesPerSecond(1_500_000L, 1500L) == 1_000_000L, "speed is average over elapsed time");
        check(UpdatePolicy.etaSeconds(1_000L, 250L, 0L) == -1L, "ETA unknown without speed");
        check(UpdatePolicy.etaSeconds(1_000L, 1_000L, 0L) == 0L, "completed download needs no time");
        check(UpdatePolicy.etaSeconds(1_000L, 250L, 250L) == 3L, "ETA computes remaining seconds");
        check(UpdatePolicy.etaSeconds(1_000L, 251L, 250L) == 3L, "ETA rounds up partial seconds");
        check(UpdatePolicy.etaSeconds(1_000L, 999L, 1_000_000L) == 1L, "ETA never shows zero while bytes remain");
        check(UpdatePolicy.etaSeconds(0L, 0L, 1L) == -1L, "invalid total has no ETA");
        check(UpdatePolicy.etaSeconds(100L, 101L, 1L) == -1L, "received beyond total has no ETA");
    }
}
