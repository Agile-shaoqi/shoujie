package com.shoujie.app;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.Adapter;
import android.widget.Spinner;

/**
 * 保留 Spinner 的 adapter/selection API，但点击时不弹出系统白色矩形下拉框，
 * 而是打开与全 App 统一的圆角选择弹窗。
 */
public class StyledSpinner extends Spinner {
    public StyledSpinner(Context context) {
        super(context);
    }

    public StyledSpinner(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public StyledSpinner(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                setPressed(true);
                return true;
            case MotionEvent.ACTION_UP:
                setPressed(false);
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                return false;
            default:
                return true;
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_SPACE) {
            performClick();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean performClick() {
        if (!isEnabled()) return false;
        Adapter adapter = getAdapter();
        if (adapter == null || adapter.getCount() == 0) return false;
        CharSequence[] labels = new CharSequence[adapter.getCount()];
        for (int i = 0; i < adapter.getCount(); i++) {
            Object item = adapter.getItem(i);
            labels[i] = item == null ? "" : String.valueOf(item);
        }
        CharSequence prompt = getPrompt();
        String title = prompt == null || prompt.length() == 0
                ? Lang.t("请选择") : Lang.t("选择") + prompt;
        new AppDialog.Builder(getContext())
                .setTitle(title)
                .setSingleChoiceItems(labels, getSelectedItemPosition(),
                        (dialog, which) -> setSelection(which))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
        return true;
    }
}
