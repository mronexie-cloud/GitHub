package com.zlc.kabao.nat;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Simple line icons drawn in code (24-unit grid, like the web version's SVG icons). */
final class Icon extends View {
    private final String kind;
    private int color;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(Context c, String kind, int color) {
        super(c); this.kind = kind; this.color = color;
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
    }
    static final float GLYPH = 0.56f;   // a 24-unit glyph fills about 3/4 of its box, so the drawn icon is about 42% of the button
    void setColor(int c) { color = c; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        // the glyph sits inside the padding; on a round button it is never more than 56% of the button
        float box = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(), getHeight() - getPaddingTop() - getPaddingBottom());
        if (getBackground() != null) box = Math.min(box, Math.min(getWidth(), getHeight()) * GLYPH);
        float s = Math.max(1, box) / 24f;
        cv.save(); cv.translate((getWidth() - 24 * s) / 2, (getHeight() - 24 * s) / 2); cv.scale(s, s);
        p.setColor(color); p.setStrokeWidth(1.7f);
        switch (kind) {
            case "home": cv.drawCircle(12, 12, 8, p); cv.drawLine(12, 4, 12, 12, p); cv.drawLine(12, 12, 18, 15.5f, p); break;
            case "cards": cv.drawRoundRect(3, 6, 21, 18, 2.5f, 2.5f, p); cv.drawLine(3, 10, 21, 10, p); cv.drawLine(7, 14.5f, 11, 14.5f, p); break;
            case "ledger": { Path a = new Path(); a.moveTo(7, 3.5f); a.lineTo(14, 3.5f); a.lineTo(18, 7.5f); a.lineTo(18, 20.5f); a.lineTo(7, 20.5f); a.close(); cv.drawPath(a, p);
                cv.drawLine(9.5f, 11, 15.5f, 11, p); cv.drawLine(9.5f, 14.5f, 15.5f, 14.5f, p); cv.drawLine(9.5f, 18, 13, 18, p); break; }
            case "eye": { Path a = new Path(); a.moveTo(2.5f, 12); a.cubicTo(6, 5.5f, 18, 5.5f, 21.5f, 12); a.cubicTo(18, 18.5f, 6, 18.5f, 2.5f, 12); cv.drawPath(a, p); cv.drawCircle(12, 12, 3, p); break; }
            case "gear": cv.drawCircle(12, 12, 3, p);
                for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; cv.drawLine(12 + (float) Math.cos(a) * 6.5f, 12 + (float) Math.sin(a) * 6.5f, 12 + (float) Math.cos(a) * 9, 12 + (float) Math.sin(a) * 9, p); }
                cv.drawCircle(12, 12, 6.5f, p); break;
            case "search": cv.drawCircle(11, 11, 6.5f, p); cv.drawLine(16, 16, 20.5f, 20.5f, p); break;
            case "grid": cv.drawRoundRect(4, 4, 11, 11, 2, 2, p); cv.drawRoundRect(13, 4, 20, 11, 2, 2, p); cv.drawRoundRect(4, 13, 11, 20, 2, 2, p); cv.drawRoundRect(13, 13, 20, 20, 2, 2, p); break;
            case "stack": cv.drawRoundRect(4, 9, 20, 20, 2.5f, 2.5f, p); cv.drawLine(6, 6.5f, 18, 6.5f, p); cv.drawLine(8, 4, 16, 4, p); break;
            case "plus": p.setStrokeWidth(2.2f); cv.drawLine(12, 5, 12, 19, p); cv.drawLine(5, 12, 19, 12, p); break;
            case "back": p.setStrokeWidth(2); cv.drawLine(15, 5, 8, 12, p); cv.drawLine(8, 12, 15, 19, p); break;
            case "left": p.setStrokeWidth(2); cv.drawLine(14, 6, 8, 12, p); cv.drawLine(8, 12, 14, 18, p); break;
            case "right": p.setStrokeWidth(2); cv.drawLine(10, 6, 16, 12, p); cv.drawLine(16, 12, 10, 18, p); break;
            case "down": cv.drawLine(12, 4, 12, 15, p); cv.drawLine(7, 10, 12, 15, p); cv.drawLine(17, 10, 12, 15, p); cv.drawLine(5, 20, 19, 20, p); break;
            case "pen": { Path a = new Path(); a.moveTo(4, 20); a.lineTo(8, 20); a.lineTo(19, 9); a.lineTo(15, 5); a.lineTo(4, 16); a.close(); cv.drawPath(a, p); break; }
            case "close": p.setStrokeWidth(2); cv.drawLine(7, 7, 17, 17, p); cv.drawLine(17, 7, 7, 17, p); break;
        }
        cv.restore();
    }
}
