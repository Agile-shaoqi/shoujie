package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

public class CheckinActivity extends ShoujieActivity {
    private static final int REQUEST_MEDIA = 701;
    private static final int REQUEST_EDIT = 702;
    private long occurrenceId;
    private Db.Occurrence occurrence;
    private boolean done;
    private boolean backfill;
    private Db.CheckinProof proof;
    private String mediaUri = "";
    private String mediaType = "";
    private EditText noteInput;
    private TextView saveButton;
    private TextView mediaButton;
    private TextView videoLabel;
    private TextView removeMedia;
    private ImageView imageView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkin);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        occurrenceId = getIntent().getLongExtra("occurrence_id", -1L);
        backfill = getIntent().getBooleanExtra("backfill", false);
        occurrence = Db.get(this).getOccurrence(occurrenceId);
        if (occurrence == null || !Util.TIME_CHECKIN.equals(occurrence.timeType)) {
            finish();
            return;
        }
        done = Util.STATUS_DONE.equals(occurrence.status);
        if (backfill && !done && !Util.canBackfill(occurrence.date)) {
            Toast.makeText(this, Lang.t("只能补前一天。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        noteInput = (EditText) findViewById(R.id.checkin_note);
        saveButton = (TextView) findViewById(R.id.checkin_save);
        mediaButton = (TextView) findViewById(R.id.checkin_media_button);
        videoLabel = (TextView) findViewById(R.id.checkin_video_label);
        removeMedia = (TextView) findViewById(R.id.checkin_remove_media);
        imageView = (ImageView) findViewById(R.id.checkin_image);

        ((TextView) findViewById(R.id.checkin_title)).setText(occurrence.title);
        ((TextView) findViewById(R.id.checkin_meta)).setText(
                (backfill ? Lang.t("补卡 · ") : "") + Util.dateLabel(occurrence.date) + " · "
                        + Db.get(this).categoryName(occurrence.categoryId));
        Db db = Db.get(this);
        ((TextView) findViewById(R.id.checkin_achievement)).setText(
                Lang.t("累计打卡 ") + db.checkinDoneCount() + Lang.t(" 次 · 连续 ")
                        + Util.checkinStreak(db.checkinDates()) + Lang.t(" 天")
                        + (done ? "" : Lang.t(" · 完成后可继续累计")));
        saveButton.setText(done ? Lang.t("保存证明")
                : Lang.t(backfill ? "完成补卡" : "完成打卡"));

        proof = db.getCheckinProof(occurrenceId);
        if (proof != null) {
            noteInput.setText(proof.note == null ? "" : proof.note);
            mediaUri = proof.mediaUri == null ? "" : proof.mediaUri;
            mediaType = proof.mediaType == null ? "" : proof.mediaType;
        }
        renderMedia();

        findViewById(R.id.checkin_back).setOnClickListener(v -> finish());
        saveButton.setOnClickListener(v -> save());
        mediaButton.setOnClickListener(v -> pickMedia());
        removeMedia.setOnClickListener(v -> {
            mediaUri = "";
            mediaType = "";
            renderMedia();
        });
        imageView.setOnClickListener(v -> ProofMedia.open(this, mediaUri, mediaType));
        videoLabel.setOnClickListener(v -> ProofMedia.open(this, mediaUri, mediaType));
        TextView skip = (TextView) findViewById(R.id.checkin_skip);
        if (skip != null) {
            boolean canSkip = !backfill && occurrence.templateId > 0
                    && Util.STATUS_PENDING.equals(occurrence.status);
            skip.setVisibility(canSkip ? View.VISIBLE : View.GONE);
            if (canSkip) {
                skip.setOnClickListener(v -> new AppDialog.Builder(this)
                        .setTitle(Lang.t("跳过这一次"))
                        .setMessage(Lang.t("只跳过 ") + Util.dateLabel(occurrence.date)
                                + Lang.t(" 这一次，之后的重复打卡不受影响。"))
                        .setPositiveButton(Lang.t("跳过"), (d, w) -> {
                            if (Db.get(this).skipOccurrence(occurrenceId)) {
                                WidgetSupport.updateAll(this);
                                Toast.makeText(this, Lang.t("已跳过这一次"), Toast.LENGTH_SHORT).show();
                                finish();
                            } else {
                                Toast.makeText(this, Lang.t("现在不能跳过这一次"), Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton(Lang.t("取消"), null)
                        .show());
            }
        }
        TextView edit = (TextView) findViewById(R.id.checkin_edit);
        if (edit != null) {
            edit.setText(Lang.t("编辑"));
            edit.setVisibility(backfill ? View.GONE : View.VISIBLE);
            edit.setOnClickListener(v -> openEdit());
        }
    }

    private void openEdit() {
        if (occurrence == null) return;
        Db db = Db.get(this);
        if (Util.STATUS_IN_PROGRESS.equals(occurrence.status)) {
            toast(Lang.t("正在专注的记录暂时不能编辑。"));
            return;
        }
        Db.Template t = occurrence.templateId > 0 && db.isTemplateActive(occurrence.templateId)
                ? db.template(occurrence.templateId) : null;
        if (t == null || !Util.TIME_CHECKIN.equals(t.timeType)) {
            launchEdit(EditSupport.SCOPE_ONE);
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("编辑打卡"))
                .setMessage(Lang.t("只改这一次：只修改当前记录，不影响重复规则。\n"
                        + "改全部重复：修改重复规则，并同步这条及之后尚未完成的记录。"))
                .setItems(new CharSequence[]{Lang.t("只改这一次"), Lang.t("改全部重复")},
                        (dialog, which) -> {
                            if (which == 0) {
                                launchEdit(EditSupport.SCOPE_ONE);
                            } else {
                                launchEdit(EditSupport.SCOPE_SERIES);
                            }
                        })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void launchEdit(String scope) {
        Intent i = new Intent(this, AddCheckinActivity.class);
        i.putExtra(EditSupport.EXTRA_OCCURRENCE_ID, occurrenceId);
        i.putExtra(EditSupport.EXTRA_SCOPE, scope);
        startActivityForResult(i, REQUEST_EDIT);
    }

    private void pickMedia() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQUEST_MEDIA);
        } catch (Exception e) {
            toast(Lang.t("无法打开文件选择器。"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EDIT) {
            if (resultCode == RESULT_OK) {
                WidgetSupport.updateAll(this);
                finish();
            }
            return;
        }
        if (requestCode != REQUEST_MEDIA || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        String type = getContentResolver().getType(uri);
        if (type == null) type = "";
        if (type.startsWith("video")) {
            mediaType = "VIDEO";
        } else if (type.startsWith("image")) {
            mediaType = "IMAGE";
        } else {
            toast(Lang.t("目前只支持图片或视频。"));
            return;
        }
        mediaUri = uri.toString();
        renderMedia();
    }

    private void renderMedia() {
        boolean hasMedia = mediaUri != null && !mediaUri.isEmpty();
        mediaButton.setText(hasMedia ? Lang.t("更换图片或视频") : Lang.t("添加图片或视频"));
        removeMedia.setVisibility(hasMedia ? View.VISIBLE : View.GONE);
        imageView.setImageDrawable(null);
        imageView.setVisibility(View.GONE);
        videoLabel.setVisibility(View.GONE);
        if (!hasMedia) return;
        if ("VIDEO".equals(mediaType)) {
            videoLabel.setText(Lang.t("已添加视频（点击播放）"));
            videoLabel.setVisibility(View.VISIBLE);
            return;
        }
        Bitmap bitmap = ProofMedia.loadImage(this, mediaUri, 900);
        if (bitmap != null) {
            imageView.setImageBitmap(bitmap);
            imageView.setVisibility(View.VISIBLE);
        } else {
            videoLabel.setText(Lang.t("已添加图片（点击查看）"));
            videoLabel.setVisibility(View.VISIBLE);
        }
    }

    private void save() {
        String note = noteInput.getText().toString().trim();
        Db db = Db.get(this);
        if (!done && backfill && !Util.canBackfill(occurrence.date)) {
            toast(Lang.t("只能补前一天。"));
            return;
        }
        db.saveCheckinProof(occurrenceId, note, mediaUri, mediaType);
        if (!done) {
            db.completeCheckin(occurrenceId);
            toast(Lang.t(backfill ? "补卡成功！" : "打卡成功！"));
            Intent result = new Intent();
            result.putExtra("occurrence_id", occurrenceId);
            result.putExtra("just_completed", true);
            setResult(RESULT_OK, result);
        } else {
            toast(Lang.t("证明已保存。"));
        }
        finish();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        WidgetSupport.updateAll(this);
    }

}
