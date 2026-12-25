package com.shoujie.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reads the newest changelog block for the once-per-update reminder. */
public final class UpdateNotes {
    private UpdateNotes() {
    }

    /** Returns {version heading, body}, or null when no changelog is available. */
    public static String[] latest(Context context) {
        try (InputStream in = context.getAssets().open(
                Lang.isEnglish() ? "changelog_en.txt" : "changelog_zh.txt")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) return null;
            String block = text.split("\\n\\s*\\n")[0].trim();
            if (block.isEmpty()) return null;
            int newline = block.indexOf('\n');
            String heading = newline < 0 ? block : block.substring(0, newline).trim();
            String body = newline < 0 ? "" : block.substring(newline + 1).trim();
            return new String[]{heading, body};
        } catch (Exception e) {
            return null;
        }
    }
}
