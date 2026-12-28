package com.ledger.kakeibo;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

public final class Theme {
    public final boolean dark;
    public final int bg, surface, subtle, border, ink, muted, placeholder;
    public final int success, warning, error;
    public final int need, want, culture, unexpected;

    private Theme(boolean dark) {
        this.dark = dark;
        if (dark) {
            bg = 0xFF111214; surface = 0xFF181A1E; subtle = 0xFF22252B; border = 0xFF2C3038;
            ink = 0xFFECEAE4; muted = 0xFF9B9A94; placeholder = 0xFF6E6D68;
            success = 0xFF52B788; warning = 0xFFE3A148; error = 0xFFE57368;
            need = 0xFF74A0C7; want = 0xFFDD9A62; culture = 0xFF6CB58E; unexpected = 0xFFD68499;
        } else {
            bg = 0xFFFAF8F4; surface = 0xFFFFFFFF; subtle = 0xFFF2EFE8; border = 0xFFE4DFD4;
            ink = 0xFF1C1B19; muted = 0xFF6B675F; placeholder = 0xFF9C968B;
            success = 0xFF2D6A4F; warning = 0xFFB4690E; error = 0xFFB83227;
            need = 0xFF3E5C76; want = 0xFFC27A3E; culture = 0xFF3F7056; unexpected = 0xFF9B4F62;
        }
    }

    public static Theme resolve(Context ctx, String mode) {
        boolean isDark;
        if ("dark".equals(mode)) isDark = true;
        else if ("light".equals(mode)) isDark = false;
        else isDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return new Theme(isDark);
    }

    public int pillarColor(Models.Pillar p) {
        if (p == null) return success;
        switch (p) {
            case NEED: return need;
            case WANT: return want;
            case CULTURE: return culture;
            case UNEXPECTED: return unexpected;
            default: return want;
        }
    }

    public int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable roundRect(Context ctx, int fill, int strokeColor, float strokeDp, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0f) d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    public static RippleDrawable ripple(Context ctx, int fill, int strokeColor, float strokeDp, float radiusDp, int rippleColor) {
        GradientDrawable base = roundRect(ctx, fill, strokeColor, strokeDp, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, roundRect(ctx, Color.WHITE, 0, 0, radiusDp));
    }
}
