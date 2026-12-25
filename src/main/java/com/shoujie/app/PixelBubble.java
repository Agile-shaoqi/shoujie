package com.shoujie.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;

/** 小羊气泡的粗颗粒像素绘制工具：阶梯圆角方框、逐字揭示、左右小尾巴。 */
final class PixelBubble {
    static final int FILL = 0xFFFFF9EC;
    static final int BORDER = 0xFF34413B;
    static final int TEXT = 0xFF26352F;
    static final int SHADOW = 0x33756B58;

    private PixelBubble() {
    }

    static List<String> wrap(String text, Paint paint, float maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String[] paras = text.split("\n", -1);
        for (String para : paras) {
            if (para.isEmpty()) {
                out.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < para.length(); i++) {
                char ch = para.charAt(i);
                String candidate = line.toString() + ch;
                if (paint.measureText(candidate) > maxWidth && line.length() > 0) {
                    int sp = line.lastIndexOf(" ");
                    if (ch < 128 && sp > 0 && sp < line.length() - 1) {
                        out.add(line.substring(0, sp));
                        String rest = line.substring(sp + 1);
                        line.setLength(0);
                        line.append(rest).append(ch);
                    } else {
                        out.add(line.toString());
                        line.setLength(0);
                        line.append(ch);
                    }
                } else {
                    line.append(ch);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    static int totalChars(List<String> lines) {
        int n = 0;
        for (String s : lines) n += s.length();
        return n;
    }

    /** 画一个阶梯缺角的像素方框。u 是像素单位（场景里为 1 个逻辑像素）。 */
    static void drawBox(Canvas canvas, float x, float y, float w, float h, float u,
                        Paint fill, Paint border, Paint shadow) {
        if (shadow != null) {
            canvas.drawRect(x + u, y + 2 * u, x + w + u, y + h + u, shadow);
            canvas.drawRect(x + 2 * u, y + u, x + w + 2 * u, y + h + 2 * u, shadow);
        }
        // 外轮廓：去掉四个角的 u×u 方块，形成像素阶梯角。
        canvas.drawRect(x + u, y, x + w - u, y + h, border);
        canvas.drawRect(x, y + u, x + w, y + h - u, border);
        // 内填充
        canvas.drawRect(x + 2 * u, y + u, x + w - 2 * u, y + h - u, fill);
        canvas.drawRect(x + u, y + 2 * u, x + w - u, y + h - 2 * u, fill);
    }

    static void drawText(Canvas canvas, List<String> lines, float x, float baseline,
                         float lineHeight, int visibleChars, Paint paint) {
        int remain = visibleChars;
        float by = baseline;
        for (String line : lines) {
            if (remain <= 0) break;
            int take = Math.min(line.length(), remain);
            if (take > 0) canvas.drawText(line, 0, take, x, by, paint);
            remain -= line.length();
            by += lineHeight;
        }
    }
}
