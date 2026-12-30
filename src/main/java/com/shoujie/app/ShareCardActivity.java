package com.shoujie.app;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * 分享卡页面：预览本周 / 本月专注周报，并离线生成 PNG 通过系统分享面板发送。
 * 不请求存储权限、不联网、不使用 file:// URI。
 */
public class ShareCardActivity extends ShoujieActivity {
    public static final String EXTRA_PERIOD = "period";
    public static final String PERIOD_WEEK = "week";
    public static final String PERIOD_MONTH = "month";
    public static final String PERIOD_YEAR = "year";
    public static final String EXTRA_GROWTH = "growth";

    private int mode;
    private boolean growth;
    private Bitmap previewBitmap;
    private ImageView previewView;
    private TextView weekButton;
    private TextView monthButton;
    private TextView yearButton;
    private TextView statusView;

    /** 从「我的」页启动时使用：默认本周，month=true 打开本月。 */
    public static Intent makeIntent(Context context, boolean month) {
        Intent i = new Intent(context, ShareCardActivity.class);
        i.putExtra(EXTRA_PERIOD, month ? PERIOD_MONTH : PERIOD_WEEK);
        return i;
    }

    /** Open the same preview/share flow for the Little Sheep growth weekly/monthly report. */
    public static Intent makeGrowthIntent(Context context) {
        Intent i = new Intent(context, ShareCardActivity.class);
        i.putExtra(EXTRA_PERIOD, PERIOD_WEEK);
        i.putExtra(EXTRA_GROWTH, true);
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_share_card);
        Skin.applySecondaryWindow(this);
        Intent intent = getIntent();
        if (intent != null) {
            if (PERIOD_YEAR.equals(intent.getStringExtra(EXTRA_PERIOD))) mode = 2;
            else if (PERIOD_MONTH.equals(intent.getStringExtra(EXTRA_PERIOD))) mode = 1;
        }
        growth = intent != null && intent.getBooleanExtra(EXTRA_GROWTH, false);
        if (!growth && mode > 1) mode = 1;
        if (savedInstanceState != null) {
            mode = savedInstanceState.getInt("mode", mode);
        }
        previewView = (ImageView) findViewById(R.id.share_preview);
        weekButton = (TextView) findViewById(R.id.share_week);
        monthButton = (TextView) findViewById(R.id.share_month);
        yearButton = (TextView) findViewById(R.id.share_year);
        statusView = (TextView) findViewById(R.id.share_status);
        if (growth) {
            TextView titleView = (TextView) findViewById(R.id.share_title);
            if (titleView != null) {
                titleView.setText(Lang.t("小羊成长小报"));
                if (Lang.isEnglish()) titleView.setTextSize(22);
            }
            TextView subtitleView = (TextView) findViewById(R.id.share_subtitle);
            if (subtitleView != null) subtitleView.setText(Lang.t("把小羊这一段时间的成长，做成一张图。"));
            TextView definitionView = (TextView) findViewById(R.id.share_definition);
            if (definitionView != null) definitionView.setText(Lang.t("口径：按周、月或本年统计成长事件；活跃天数为有成长事件的天数；连续成长截至今天。")); 
            if (previewView != null) previewView.setContentDescription(Lang.t("小羊成长周报预览图"));
            View shareBtn = findViewById(R.id.share_send);
            if (shareBtn != null) shareBtn.setContentDescription(Lang.t("分享小羊成长周报图片"));
        }
        View back = findViewById(R.id.share_back);
        if (back != null) {
            back.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }
        if (weekButton != null) {
            weekButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (mode != 0) {
                        mode = 0;
                        render();
                    }
                }
            });
        }
        if (monthButton != null) {
            monthButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (mode != 1) {
                        mode = 1;
                        render();
                    }
                }
            });
        }
        if (yearButton != null) {
            yearButton.setVisibility(growth ? View.VISIBLE : View.GONE);
            yearButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (mode != 2 && growth) {
                        mode = 2;
                        render();
                    }
                }
            });
        }
        View share = findViewById(R.id.share_send);
        if (share != null) {
            share.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareCard();
                }
            });
        }
        Ui.bindPressAnimations(findViewById(android.R.id.content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (previewView != null) render();
        Skin.applyAccentToView(this, findViewById(android.R.id.content));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (outState != null) outState.putInt("mode", mode);
    }

    @Override
    protected void onDestroy() {
        if (previewView != null) previewView.setImageDrawable(null);
        if (previewBitmap != null) {
            previewBitmap.recycle();
            previewBitmap = null;
        }
        super.onDestroy();
    }

    private void render() {
        stylePeriods();
        try {
            Bitmap bmp = growth ? GrowthReportCard.render(this, mode) : WeeklyReportCard.render(this, mode == 1);
            if (bmp == null) {
                setStatus(Lang.t("生成图片失败，请稍后重试。"));
                return;
            }
            Bitmap old = previewBitmap;
            previewBitmap = bmp;
            previewView.setImageBitmap(bmp);
            if (old != null && old != bmp) old.recycle();
            if (growth) {
                String label = mode == 2 ? Lang.t("今年的成长年报")
                        : (mode == 1 ? Lang.t("本月成长月报") : Lang.t("本周成长周报"));
                setStatus(Lang.t("已生成") + label + Lang.t("（1080 × 1350）"));
            } else {
                setStatus(mode == 1 ? Lang.t("已生成本月分享图（1080 × 1350）")
                        : Lang.t("已生成本周分享图（1080 × 1350）"));
            }
        } catch (Exception e) {
            setStatus(Lang.t("生成图片失败，请稍后重试。"));
        }
        Skin.applyAccentToView(this, findViewById(android.R.id.content));
    }

    private void stylePeriods() {
        if (weekButton != null) stylePeriod(weekButton, mode == 0);
        if (monthButton != null) stylePeriod(monthButton, mode == 1);
        if (yearButton != null) stylePeriod(yearButton, mode == 2);
    }

    private void stylePeriod(TextView tv, boolean selected) {
        tv.setBackgroundResource(selected ? R.drawable.bg_button_soft : R.drawable.bg_button_secondary);
        tv.setTextColor(getColor(selected ? R.color.accent_dark : R.color.ink));
    }

    private void setStatus(String text) {
        if (statusView != null) statusView.setText(text == null ? "" : text);
    }

    private void shareCard() {
        Bitmap bmp = previewBitmap;
        if (bmp == null || bmp.isRecycled()) {
            render();
            bmp = previewBitmap;
        }
        if (bmp == null || bmp.isRecycled()) {
            String msg = Lang.t("还没有生成图片，请稍后重试。");
            setStatus(msg);
            toast(msg);
            return;
        }
        try {
            File file = growth
                    ? ShareFileProvider.growthReportFile(this, mode, Util.today())
                    : ShareFileProvider.reportFile(this, mode == 1, Util.today());
            writePng(bmp, file);
            cleanupOld(file);
            Uri uri = ShareFileProvider.uriFor(this, file);
            if (uri == null) throw new IOException("cannot build share uri");
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, growth
                    ? GrowthReportCard.title(mode) : WeeklyReportCard.title(mode == 1));
            send.setClipData(ClipData.newRawUri("report", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, Lang.t("分享图片"));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
            setStatus(Lang.t("正在打开系统分享面板…"));
        } catch (ActivityNotFoundException e) {
            String msg = Lang.t("没有找到可用的分享应用。");
            setStatus(msg);
            toast(msg);
        } catch (Exception e) {
            String msg = Lang.t("生成分享图片失败，请重试。");
            setStatus(msg);
            toast(msg);
        }
    }

    private void cleanupOld(File keep) {
        try {
            File dir = keep.getParentFile();
            if (dir == null) return;
            File[] files = dir.listFiles();
            if (files == null) return;
            String keepPath = keep.getAbsolutePath();
            for (File f : files) {
                if (f == null || !f.isFile()) continue;
                if (f.getAbsolutePath().equals(keepPath)) continue;
                String name = f.getName();
                if (name.endsWith(".png") || name.endsWith(".tmp")) f.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private static void writePng(Bitmap bmp, File out) throws IOException {
        if (out == null) throw new IOException("no output file");
        File dir = out.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs() && !dir.exists()) {
            throw new IOException("cannot create share dir");
        }
        File tmp = new File(dir, out.getName() + ".tmp");
        FileOutputStream fos = null;
        boolean ok = false;
        try {
            fos = new FileOutputStream(tmp);
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                throw new IOException("png compress failed");
            }
            fos.flush();
            try {
                fos.getFD().sync();
            } catch (Exception ignored) {
            }
            ok = true;
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (Exception ignored) {
                }
            }
            if (!ok) tmp.delete();
        }
        if (out.exists() && !out.delete()) {
            tmp.delete();
            throw new IOException("cannot replace old file");
        }
        if (!tmp.renameTo(out)) {
            tmp.delete();
            throw new IOException("cannot move file");
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
