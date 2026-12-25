package com.shoujie.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.Toast;

import java.io.InputStream;

public final class ProofMedia {
    private ProofMedia() {
    }

    public static boolean hasProof(Db.CheckinProof proof) {
        return proof != null
                && ((proof.note != null && !proof.note.trim().isEmpty())
                || (proof.mediaUri != null && !proof.mediaUri.isEmpty()));
    }

    public static String summary(Db.CheckinProof proof) {
        if (proof == null) return Lang.t("未添加证明");
        StringBuilder sb = new StringBuilder();
        if (proof.mediaUri != null && !proof.mediaUri.isEmpty()) {
            sb.append(proof.mediaType != null && proof.mediaType.startsWith("video")
                    ? Lang.t("视频") : Lang.t("图片"));
        }
        if (proof.note != null && !proof.note.trim().isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            String note = proof.note.trim().replace('\n', ' ');
            if (note.length() > 30) note = note.substring(0, 30) + "…";
            sb.append("“").append(note).append("”");
        }
        return sb.length() == 0 ? Lang.t("未添加证明") : Lang.t("证明：") + sb;
    }

    public static Bitmap loadImage(Context context, String uriString, int maxPx) {
        if (uriString == null || uriString.isEmpty()) return null;
        try {
            Uri uri = Uri.parse(uriString);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > maxPx || bounds.outHeight / sample > maxPx) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void open(Context context, String uriString, String mediaType) {
        if (uriString == null || uriString.isEmpty()) return;
        try {
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(Uri.parse(uriString),
                    mediaType != null && mediaType.startsWith("video") ? "video/*" : "image/*");
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(view);
        } catch (Exception e) {
            Toast.makeText(context, Lang.t("无法打开这个附件。"), Toast.LENGTH_SHORT).show();
        }
    }
}
