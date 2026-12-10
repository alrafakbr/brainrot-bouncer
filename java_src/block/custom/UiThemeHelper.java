package block.custom;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.TextView;

/**
 * Shared monochrome UI styling primitives for Brainrot Bouncer dialogs and overlays.
 */
final class UiThemeHelper {
    static final int BG_DARK = 0xFF161616;
    static final int BG_CARD = 0xFF222222;
    static final int BG_ELEVATED = 0xFF2C2C2C;
    static final int BG_PILL = 0xEE1C1C1C;
    static final int TEXT_PRIMARY = 0xFFE6E6E6;
    static final int TEXT_SECONDARY = 0xFF9E9E9E;
    static final int OUTLINE_GRAY = 0xFF5A5A5A;

    private UiThemeHelper() {}

    static int dp(Context ctx, int dp) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()
        ));
    }

    static GradientDrawable roundedBox(int fillColor, int strokeColor, int radiusPx, int strokePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0 && strokeColor != 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    static void styleDialog(Context ctx, AlertDialog dialog) {
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(BG_DARK));
        }
        int titleId = ctx.getResources().getIdentifier("alertTitle", "id", "android");
        if (titleId != 0) {
            TextView tv = dialog.findViewById(titleId);
            if (tv != null) tv.setTextColor(TEXT_PRIMARY);
        }
        Button pos = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        Button neg = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        Button neu = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
        if (pos != null) pos.setTextColor(TEXT_PRIMARY);
        if (neg != null) neg.setTextColor(TEXT_SECONDARY);
        if (neu != null) neu.setTextColor(TEXT_SECONDARY);
    }
}
