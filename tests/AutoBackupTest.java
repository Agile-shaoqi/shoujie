package com.shoujie.app;

import java.io.File;
import java.io.FileOutputStream;

public class AutoBackupTest {
    public static void main(String[] args) {
        check("1023 B".equals(com.shoujie.app.AutoBackup.readableSize(1023)), "bytes size");
        check("1.0 KB".equals(com.shoujie.app.AutoBackup.readableSize(1024)), "KB size");
        check("1.0 MB".equals(com.shoujie.app.AutoBackup.readableSize(1024L * 1024L)), "MB size");
        retentionTest();
        System.out.println("AutoBackupTest passed");

    }
    private static void retentionTest() {
        File dir = new File(System.getProperty("java.io.tmpdir"), "shoujie-auto-retention-" + System.nanoTime());
        dir.mkdirs();
        try {
            for (int i = 0; i < 10; i++) {
                File f = new File(dir, "auto-2026-01-" + String.format("%02d", i + 1) + ".zip");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(i);
                }
                f.setLastModified(1000L + i * 1000L);
            }
            AutoBackup.prune(dir, "auto-", 7);
            File[] left = dir.listFiles();
            check(left != null && left.length == 7, "retention keeps 7 files");
            if (left != null) {
                for (File f : left) {
                    check(f.getName().compareTo("auto-2026-01-04.zip") >= 0, "oldest files pruned");
                }
            }
        } catch (Exception e) {
            throw new AssertionError("retention test failed: " + e);
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
}
