package com.shoujie.app;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Four-page annual growth book, opened from the Me tab. */
public final class YearInReviewActivity extends ShoujieActivity implements YearBookView.Listener {
    private int year;
    private YearBookView view;
    private YearBookPolicy.Recap recap;

    public static int currentYear() {
        return Util.reviewYear();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        year = getIntent().getIntExtra("year", 0);
        if (year <= 0) year = currentYear();
        if (year <= 0) {
            toast(Lang.t("年度回顾在每年 12 月 16 日至次年 1 月 15 日开放。"));
            finish();
            return;
        }
        recap = load(year);
        view = new YearBookView(this, recap, isClaimed());
        view.setListener(this);
        setContentView(view);
    }

    private boolean isClaimed() {
        return getSharedPreferences("shoujie", MODE_PRIVATE)
                .getBoolean("yearbook_badge_" + year, false);
    }

    private YearBookPolicy.Recap load(int y) {
        List<YearBookPolicy.Entry> entries = new ArrayList<>();
        List<Db.Session> sessions = Db.get(this).endedSessionsForYear(y);
        Calendar cal = Calendar.getInstance();
        for (Db.Session s : sessions) {
            if (s == null || s.accumulated <= 0L || s.date == null) continue;
            long seconds = Math.round(s.accumulated / 1000.0);
            if (seconds <= 0L) continue;
            int hour = 0;
            if (s.startedAt > 0L) {
                cal.setTimeInMillis(s.startedAt);
                hour = cal.get(Calendar.HOUR_OF_DAY);
            }
            boolean completed = FocusFlow.CAT_ON_PLAN.equals(s.interruptCategory)
                    || "按计划结束".equals(s.endReason);
            entries.add(new YearBookPolicy.Entry(s.date, seconds, completed, hour));
        }
        YearBookPolicy.Recap r = YearBookPolicy.summarize(y, entries);
        Set<String> wake = RoutineCheckins.markedDates(this, RoutineCheckins.WAKE, y);
        Set<String> sleep = RoutineCheckins.markedDates(this, RoutineCheckins.SLEEP, y);
        r.routineWakeDays = wake.size();
        r.routineSleepDays = sleep.size();
        r.routineWakeLongest = RoutineCheckins.longestStreakInYear(wake, y);
        r.routineSleepLongest = RoutineCheckins.longestStreakInYear(sleep, y);
        return r;
    }

    @Override public void onClose() {
        finish();
    }

    @Override public void onClaim() {
        if (!isClaimed()) {
            getSharedPreferences("shoujie", MODE_PRIVATE).edit()
                    .putBoolean("yearbook_badge_" + year, true).apply();
            view.setClaimed(true);
            toast(Lang.t("年度徽章已收下。"));
        } else {
            toast(Lang.t("年度徽章已收下。"));
        }
    }

    @Override public void onReplay() {
        view.goFirst();
    }

    @Override public void onShare() {
        try {
            Bitmap bmp = view.renderPage(0);
            File file = new File(ShareFileProvider.dir(this),
                    String.format(Locale.ROOT, "shoujie-yearbook-%04d.png", year));
            writePng(bmp, file);
            Uri uri = ShareFileProvider.uriFor(this, file);
            if (uri == null) throw new IOException("cannot build share uri");
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, Lang.t("年度回顾 · ") + year);
            send.setClipData(ClipData.newRawUri("yearbook", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, Lang.t("分享年度卡片"));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (Exception e) {
            toast(Lang.t("生成分享图片失败，请重试。"));
        }
    }

    private static void writePng(Bitmap bmp, File out) throws IOException {
        File dir = out.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs() && !dir.exists()) {
            throw new IOException("cannot create share dir");
        }
        File tmp = new File(dir, out.getName() + ".tmp");
        FileOutputStream fos = null;
        boolean ok = false;
        try {
            fos = new FileOutputStream(tmp);
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)) throw new IOException("png failed");
            fos.flush();
            if (tmp.renameTo(out)) ok = true;
            else throw new IOException("rename failed");
        } finally {
            try { if (fos != null) fos.close(); } catch (Exception ignored) {}
            if (!ok) {
                if (tmp.exists()) tmp.delete();
                if (out.exists()) out.delete();
            }
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
