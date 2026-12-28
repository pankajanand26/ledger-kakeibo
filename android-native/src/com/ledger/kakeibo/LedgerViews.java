package com.ledger.kakeibo;

import android.content.Context;
import android.graphics.*;
import android.view.View;

public final class LedgerViews {

    /** Draws a crisp dotted leader line filling available horizontal width. */
    public static class DottedLineView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        public DottedLineView(Context ctx, int color) {
            super(ctx);
            paint.setColor(color);
            paint.setStrokeWidth(Theme.dp(ctx, 1.1f));
            paint.setStyle(Paint.Style.STROKE);
            float dot = Theme.dp(ctx, 1.2f);
            float gap = Theme.dp(ctx, 3.2f);
            paint.setPathEffect(new DashPathEffect(new float[]{dot, gap}, 0));
        }
        @Override protected void onDraw(Canvas c) {
            float y = getHeight() * 0.62f;
            c.drawLine(0, y, getWidth(), y, paint);
        }
    }

    /** Thin horizontal budget pace bar with optional vertical "today" tick marker. */
    public static class PaceBarView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float frac, tickFrac;
        private final boolean showTick;

        public PaceBarView(Context ctx, int trackColor, int fillColor, int tickColor, float frac, boolean showTick, float tickFrac) {
            super(ctx);
            this.frac = Math.max(0f, Math.min(1f, frac));
            this.tickFrac = Math.max(0f, Math.min(1f, tickFrac));
            this.showTick = showTick;
            bg.setColor(trackColor);
            fg.setColor(fillColor);
            tick.setColor(tickColor);
            tick.setStrokeWidth(Theme.dp(ctx, 1.6f));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float barH = h * 0.45f;
            float top = (h - barH) / 2f;
            float r = barH / 2f;
            c.drawRoundRect(0, top, w, top + barH, r, r, bg);
            if (frac > 0f) {
                c.drawRoundRect(0, top, Math.max(barH, w * frac), top + barH, r, r, fg);
            }
            if (showTick) {
                float x = Math.max(1f, Math.min(w - 1f, w * tickFrac));
                c.drawLine(x, 0, x, h, tick);
            }
        }
    }

    /** Proportional 4-pillar Kakeibo stacked horizontal ribbon. */
    public static class PillarRibbonView extends View {
        private final float[] weights;
        private final int[] colors;
        private final int track;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float gap;

        public PillarRibbonView(Context ctx, float[] weights, int[] colors, int track) {
            super(ctx);
            this.weights = weights; this.colors = colors; this.track = track;
            this.gap = Theme.dp(ctx, 2f);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            p.setColor(track);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            float sum = 0; int count = 0;
            for (float wt : weights) { if (wt > 0) { sum += wt; count++; } }
            if (sum <= 0) return;
            float usable = Math.max(0, w - Math.max(0, count - 1) * gap);
            float x = 0;
            Path clip = new Path();
            clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] <= 0) continue;
                float seg = usable * (weights[i] / sum);
                p.setColor(colors[i]);
                c.drawRect(x, 0, x + seg, h, p);
                x += seg + gap;
            }
            c.restore();
        }
    }

    /** Minimalist geometric line icon drawn cleanly at any DPI. */
    public static class IconView extends View {
        private final String name;
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        public IconView(Context ctx, String name, int color, float strokeDp) {
            super(ctx);
            this.name = name;
            stroke.setColor(color);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Theme.dp(ctx, strokeDp));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            fill.setColor(color);
            fill.setStyle(Paint.Style.FILL);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h) / 24f;
            c.save();
            c.translate((w - 24f * s) / 2f, (h - 24f * s) / 2f);
            c.scale(s, s);
            switch (name) {
                case "cashbook":
                    c.drawLine(4, 6, 20, 6, stroke);
                    c.drawLine(4, 12, 14, 12, stroke);
                    c.drawLine(4, 18, 17, 18, stroke);
                    break;
                case "calendar":
                    c.drawRoundRect(3, 5, 21, 20, 2.5f, 2.5f, stroke);
                    c.drawLine(3, 10, 21, 10, stroke);
                    c.drawLine(8, 3, 8, 6.5f, stroke);
                    c.drawLine(16, 3, 16, 6.5f, stroke);
                    c.drawCircle(8.5f, 14.5f, 1.1f, fill);
                    c.drawCircle(12f, 14.5f, 1.1f, fill);
                    break;
                case "pillars":
                    c.drawLine(6, 20, 6, 11, stroke);
                    c.drawLine(12, 20, 12, 5, stroke);
                    c.drawLine(18, 20, 18, 14, stroke);
                    c.drawLine(3.5f, 20, 20.5f, 20, stroke);
                    break;
                case "recurring":
                    RectF rf = new RectF(4.5f, 4.5f, 19.5f, 19.5f);
                    c.drawArc(rf, -55, 290, false, stroke);
                    c.drawLine(17, 3.5f, 18.8f, 7.6f, stroke);
                    c.drawLine(14.5f, 7.8f, 18.8f, 7.6f, stroke);
                    break;
                case "data":
                    c.drawCircle(12, 12, 3.2f, stroke);
                    c.drawCircle(12, 12, 8.2f, stroke);
                    break;
                case "search":
                    c.drawCircle(10.5f, 10.5f, 6.2f, stroke);
                    c.drawLine(15.2f, 15.2f, 20, 20, stroke);
                    break;
                case "plus":
                    c.drawLine(12, 5, 12, 19, stroke);
                    c.drawLine(5, 12, 19, 12, stroke);
                    break;
                case "left":
                    c.drawLine(14.5f, 6, 8.5f, 12, stroke);
                    c.drawLine(8.5f, 12, 14.5f, 18, stroke);
                    break;
                case "right":
                    c.drawLine(9.5f, 6, 15.5f, 12, stroke);
                    c.drawLine(15.5f, 12, 9.5f, 18, stroke);
                    break;
                case "close":
                    c.drawLine(6, 6, 18, 18, stroke);
                    c.drawLine(18, 6, 6, 18, stroke);
                    break;
                case "dot":
                    c.drawCircle(12, 12, 8, fill);
                    break;
            }
            c.restore();
        }
    }
}
