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
            case "food": cv.drawLine(7, 3, 7, 21, p); cv.drawLine(5, 3, 5, 8, p); cv.drawLine(9, 3, 9, 8, p); cv.drawArc(new RectF(5, 5, 9, 11), 0, 180, false, p);
                { Path a = new Path(); a.moveTo(17, 21); a.lineTo(17, 3); a.cubicTo(14, 5, 14, 11, 17, 12); cv.drawPath(a, p); } break;
            case "bag": { Path a = new Path(); a.moveTo(5, 8); a.lineTo(19, 8); a.lineTo(18, 20); a.lineTo(6, 20); a.close(); cv.drawPath(a, p); cv.drawArc(new RectF(9, 3, 15, 11), 180, 180, false, p); break; }
            case "car": { Path a = new Path(); a.moveTo(4, 16); a.lineTo(4, 11.5f); a.lineTo(6.5f, 6); a.lineTo(17.5f, 6); a.lineTo(20, 11.5f); a.lineTo(20, 16); a.close(); cv.drawPath(a, p);
                cv.drawLine(4, 11.5f, 20, 11.5f, p); cv.drawLine(7, 16, 7, 19, p); cv.drawLine(17, 16, 17, 19, p); cv.drawCircle(8, 13.8f, .6f, p); cv.drawCircle(16, 13.8f, .6f, p); break; }
            case "house": { Path a = new Path(); a.moveTo(3.5f, 11); a.lineTo(12, 4); a.lineTo(20.5f, 11); cv.drawPath(a, p); Path b = new Path(); b.moveTo(6, 9.5f); b.lineTo(6, 20); b.lineTo(18, 20); b.lineTo(18, 9.5f); cv.drawPath(b, p); cv.drawLine(10, 20, 10, 14, p); cv.drawLine(14, 20, 14, 14, p); cv.drawLine(10, 14, 14, 14, p); break; }
            case "game": cv.drawRoundRect(3, 7, 21, 17, 5, 5, p); cv.drawLine(8, 10, 8, 14, p); cv.drawLine(6, 12, 10, 12, p); cv.drawCircle(15.5f, 11, .7f, p); cv.drawCircle(17.5f, 13, .7f, p); break;
            case "med": cv.drawRoundRect(3.5f, 3.5f, 20.5f, 20.5f, 4, 4, p); cv.drawLine(12, 7.5f, 12, 16.5f, p); cv.drawLine(7.5f, 12, 16.5f, 12, p); break;
            case "gift": cv.drawRect(4, 9, 20, 20, p); cv.drawLine(12, 9, 12, 20, p); cv.drawLine(4, 13, 20, 13, p);
                cv.drawArc(new RectF(7, 5, 12, 9.5f), 90, 270, false, p); cv.drawArc(new RectF(12, 5, 17, 9.5f), -180, 270, false, p); break;
            case "plane": { Path a = new Path(); a.moveTo(12, 3); a.cubicTo(13, 3, 13.2f, 5, 13.2f, 7); a.lineTo(13.2f, 10); a.lineTo(20.5f, 14); a.lineTo(20.5f, 15.5f); a.lineTo(13.2f, 13.5f); a.lineTo(13.2f, 17.5f); a.lineTo(15.5f, 19.5f); a.lineTo(15.5f, 21);
                a.lineTo(12, 20); a.lineTo(8.5f, 21); a.lineTo(8.5f, 19.5f); a.lineTo(10.8f, 17.5f); a.lineTo(10.8f, 13.5f); a.lineTo(3.5f, 15.5f); a.lineTo(3.5f, 14); a.lineTo(10.8f, 10); a.lineTo(10.8f, 7); a.cubicTo(10.8f, 5, 11, 3, 12, 3); a.close(); cv.drawPath(a, p); break; }
            case "parking": cv.drawRoundRect(3.5f, 3.5f, 20.5f, 20.5f, 4, 4, p); { Path a = new Path(); a.moveTo(9.5f, 17); a.lineTo(9.5f, 7.5f); a.lineTo(13, 7.5f); a.cubicTo(16.5f, 7.5f, 16.5f, 12.5f, 13, 12.5f); a.lineTo(9.5f, 12.5f); cv.drawPath(a, p); } break;
            case "wrench": { Path a = new Path(); a.moveTo(14.5f, 4); a.cubicTo(11.5f, 4, 10, 7, 11, 9.5f); a.lineTo(4, 16.5f); a.lineTo(7.5f, 20); a.lineTo(14.5f, 13); a.cubicTo(17, 14, 20, 12.5f, 20, 9.5f); a.lineTo(17, 11); a.lineTo(14.5f, 9.5f); a.lineTo(13, 7); a.lineTo(14.5f, 4); a.close(); cv.drawPath(a, p); break; }
            case "bolt": { Path a = new Path(); a.moveTo(13, 3); a.lineTo(5.5f, 13.5f); a.lineTo(11.5f, 13.5f); a.lineTo(10.5f, 21); a.lineTo(18.5f, 10); a.lineTo(12.5f, 10); a.close(); cv.drawPath(a, p); break; }
            case "phone": cv.drawRoundRect(7, 3, 17, 21, 2.5f, 2.5f, p); cv.drawLine(11, 18, 13, 18, p); break;
            case "book": { Path a = new Path(); a.moveTo(4, 5); a.cubicTo(7, 4, 10, 4.5f, 12, 6.5f); a.cubicTo(14, 4.5f, 17, 4, 20, 5); a.lineTo(20, 19); a.cubicTo(17, 18, 14, 18.5f, 12, 20); a.cubicTo(10, 18.5f, 7, 18, 4, 19); a.close(); cv.drawPath(a, p); cv.drawLine(12, 6.5f, 12, 20, p); break; }
            case "basket": { Path a = new Path(); a.moveTo(3.5f, 10); a.lineTo(20.5f, 10); a.lineTo(18.5f, 20); a.lineTo(5.5f, 20); a.close(); cv.drawPath(a, p); cv.drawLine(8, 10, 11, 4, p); cv.drawLine(16, 10, 13, 4, p); cv.drawLine(9.5f, 13, 9.5f, 17, p); cv.drawLine(14.5f, 13, 14.5f, 17, p); break; }
            case "more": { Paint f = new Paint(p); f.setStyle(Paint.Style.FILL); cv.drawCircle(6, 12, 1.4f, f); cv.drawCircle(12, 12, 1.4f, f); cv.drawCircle(18, 12, 1.4f, f); break; }
            case "money": cv.drawRoundRect(3, 6.5f, 21, 17.5f, 2, 2, p); cv.drawCircle(12, 12, 2.8f, p); cv.drawLine(6, 9.5f, 6, 9.6f, p); cv.drawLine(18, 14.5f, 18, 14.6f, p); break;
            case "medal": cv.drawCircle(12, 14.5f, 5.5f, p); cv.drawLine(8.5f, 3, 10.5f, 9.5f, p); cv.drawLine(15.5f, 3, 13.5f, 9.5f, p); cv.drawCircle(12, 14.5f, 2, p); break;
            case "trend": cv.drawLine(4, 20, 20, 20, p); { Path a = new Path(); a.moveTo(5, 16); a.lineTo(10, 11); a.lineTo(13.5f, 14); a.lineTo(19.5f, 7); cv.drawPath(a, p); } cv.drawLine(19.5f, 7, 15.5f, 7, p); cv.drawLine(19.5f, 7, 19.5f, 11, p); break;
            case "refund": cv.drawArc(new RectF(4.5f, 4.5f, 19.5f, 19.5f), -60, 300, false, p); cv.drawLine(5, 4, 5, 9, p); cv.drawLine(5, 9, 10, 9, p); cv.drawLine(12, 8, 12, 16, p); cv.drawLine(9.5f, 10, 14.5f, 10, p); break;
            case "envelope": cv.drawRoundRect(5, 3, 19, 21, 2, 2, p); { Path a = new Path(); a.moveTo(5, 7.5f); a.quadTo(12, 12, 19, 7.5f); cv.drawPath(a, p); } cv.drawCircle(12, 11, 1.8f, p); break;
            case "briefcase": cv.drawRoundRect(3.5f, 7.5f, 20.5f, 19.5f, 2, 2, p); { Path a = new Path(); a.moveTo(9, 7.5f); a.lineTo(9, 5); a.lineTo(15, 5); a.lineTo(15, 7.5f); cv.drawPath(a, p); } cv.drawLine(3.5f, 12.5f, 20.5f, 12.5f, p); break;
            case "transfer": cv.drawLine(4, 8.5f, 19, 8.5f, p); cv.drawLine(15.5f, 5, 19, 8.5f, p); cv.drawLine(15.5f, 12, 19, 8.5f, p);
                cv.drawLine(20, 15.5f, 5, 15.5f, p); cv.drawLine(8.5f, 12, 5, 15.5f, p); cv.drawLine(8.5f, 19, 5, 15.5f, p); break;
            case "repay": cv.drawRoundRect(3, 6, 21, 18, 2.5f, 2.5f, p); cv.drawLine(3, 10, 21, 10, p); { Path a = new Path(); a.moveTo(12.5f, 14.5f); a.lineTo(14.5f, 16); a.lineTo(18, 12.5f); cv.drawPath(a, p); } break;
            case "close": p.setStrokeWidth(2); cv.drawLine(7, 7, 17, 17, p); cv.drawLine(17, 7, 7, 17, p); break;
        }
        cv.restore();
    }
}
