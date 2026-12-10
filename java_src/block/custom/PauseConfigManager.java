package block.custom;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;

public final class PauseConfigManager {
    private static final String PREF_FILE = "pause_enhancer_v1";
    private static WeakReference<Activity> currentActivityRef = null;
    private static Context appContextRef = null;

    public static final String KEY_REELS_MAX_PLAYS = "social_reels_max_plays_v4";
    public static final String KEY_REELS_COOLDOWN_SEC = "social_reels_cooldown_sec_v2";

    public static final String KEY_REQUIRE_INTENTION = "pause_require_intention";
    public static final String KEY_INTENTION_PROMPT = "pause_intention_prompt";
    public static final String KEY_PAUSE_COOLDOWN_MIN = "pause_cooldown_minutes";
    public static final String KEY_LAST_PAUSE_TS = "pause_last_timestamp_ms";
    public static final String KEY_CUSTOM_WAIT_SEC = "pause_custom_wait_override_sec";

    private static final int BG_DARK = UiThemeHelper.BG_DARK;
    private static final int BG_CARD = UiThemeHelper.BG_CARD;
    private static final int TEXT_PRIMARY = UiThemeHelper.TEXT_PRIMARY;
    private static final int TEXT_SECONDARY = UiThemeHelper.TEXT_SECONDARY;
    private static final int OUTLINE_GRAY = UiThemeHelper.OUTLINE_GRAY;

    private PauseConfigManager() {}

    public static void init(Application app) {
        if (app == null) return;
        appContextRef = app.getApplicationContext();
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) { currentActivityRef = new WeakReference<>(a); }
            @Override public void onActivityStarted(Activity a) { currentActivityRef = new WeakReference<>(a); }
            @Override public void onActivityResumed(Activity a) { currentActivityRef = new WeakReference<>(a); }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    public static Activity getCurrentActivity() {
        return currentActivityRef != null ? currentActivityRef.get() : null;
    }

    public static void gatePauseWithActiveActivity(final Runnable proceed) {
        Activity act = getCurrentActivity();
        Context ctx = act != null ? act : appContextRef;
        if (ctx == null) {
            proceed.run();
            return;
        }
        gatePauseAction(ctx, proceed);
    }

    public static void gatePauseInt(final Object a13Obj, final int minutes) {
        gatePauseWithActiveActivity(() -> {
            if (a13Obj != null) {
                try {
                    a13Obj.getClass().getMethod("g", Object.class).invoke(a13Obj, Integer.valueOf(minutes));
                } catch (Exception ignored) {}
            }
        });
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
    }

    public static int getReelsMaxPlays(Context ctx) {
        return Math.max(1, prefs(ctx).getInt(KEY_REELS_MAX_PLAYS, 1));
    }

    public static int getReelsCooldownSeconds(Context ctx) {
        return Math.max(10, prefs(ctx).getInt(KEY_REELS_COOLDOWN_SEC, 60));
    }

    public static boolean isIntentionRequired(Context ctx) {
        return prefs(ctx).getBoolean(KEY_REQUIRE_INTENTION, false);
    }

    public static String getIntentionPrompt(Context ctx) {
        return prefs(ctx).getString(KEY_INTENTION_PROMPT, "Why do you need to pause this block right now?");
    }

    public static int getPauseCooldownMinutes(Context ctx) {
        return Math.max(0, prefs(ctx).getInt(KEY_PAUSE_COOLDOWN_MIN, 0));
    }

    public static int getCustomWaitOverrideSeconds(Context ctx) {
        return Math.max(0, prefs(ctx).getInt(KEY_CUSTOM_WAIT_SEC, 0));
    }

    public static void recordPauseTimestamp(Context ctx) {
        prefs(ctx).edit().putLong(KEY_LAST_PAUSE_TS, System.currentTimeMillis()).apply();
    }

    public static long getCooldownRemainingMillis(Context ctx) {
        int cdMin = getPauseCooldownMinutes(ctx);
        if (cdMin <= 0) return 0L;
        long last = prefs(ctx).getLong(KEY_LAST_PAUSE_TS, 0L);
        if (last <= 0L) return 0L;
        long endsAt = last + (cdMin * 60_000L);
        long rem = endsAt - System.currentTimeMillis();
        return rem > 0L ? rem : 0L;
    }

    public static void gatePauseAction(final Context ctx, final Runnable proceed) {
        long remMs = getCooldownRemainingMillis(ctx);
        if (remMs > 0L) {
            long secs = (remMs + 999L) / 1000L;
            long mins = secs / 60L;
            long remSec = secs % 60L;
            String msg = mins > 0
                ? String.format("Pause cooldown active: %dm %ds left", mins, remSec)
                : String.format("Pause cooldown active: %ds left", remSec);
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
            return;
        }

        if (!isIntentionRequired(ctx) || !(ctx instanceof Activity)) {
            recordPauseTimestamp(ctx);
            proceed.run();
            return;
        }

        int pad = dp(ctx, 18);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, dp(ctx, 8));
        root.setBackgroundColor(BG_DARK);

        TextView promptView = new TextView(ctx);
        promptView.setText(getIntentionPrompt(ctx));
        promptView.setTextColor(TEXT_PRIMARY);
        promptView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        promptView.setPadding(0, 0, 0, dp(ctx, 10));
        root.addView(promptView);

        final EditText input = new EditText(ctx);
        input.setHint("Write a short intention before unblocking...");
        input.setHintTextColor(TEXT_SECONDARY);
        input.setTextColor(TEXT_PRIMARY);
        input.setBackground(roundedBox(BG_CARD, OUTLINE_GRAY, dp(ctx, 8), dp(ctx, 1)));
        int inPad = dp(ctx, 12);
        input.setPadding(inPad, inPad, inPad, inPad);
        input.setMinLines(2);
        root.addView(input);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
            .setTitle("Confirm Intention")
            .setView(root)
            .setPositiveButton("Continue Pause", null)
            .setNegativeButton("Stay Focused", null)
            .create();

        dialog.setOnShowListener(d -> {
            styleDialog(ctx, dialog);
            Button pos = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (pos != null) {
                pos.setOnClickListener(v -> {
                    String txt = input.getText().toString().trim();
                    if (txt.length() < 3) {
                        Toast.makeText(ctx, "Enter at least 3 characters.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    recordPauseTimestamp(ctx);
                    dialog.dismiss();
                    proceed.run();
                });
            }
        });
        dialog.show();
    }

    public static void openControlCenterDialog(final Context ctx) {
        if (ctx == null) return;
        int pad = dp(ctx, 16);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(BG_DARK);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(BG_DARK);
        scroll.addView(root);

        TextView note = new TextView(ctx);
        note.setText("Only active when selected in an enabled Block Group (Choose targets).");
        note.setTextColor(TEXT_SECONDARY);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setPadding(0, 0, 0, dp(ctx, 10));
        root.addView(note);

        addSectionHeader(ctx, root, "Short-Form Content Rules");

        final EditText maxPlaysEt = addNumberField(
            ctx,
            root,
            "Allowed short-form plays per interval (default 1; >1 triggers block)",
            getReelsMaxPlays(ctx)
        );
        final EditText cooldownSecEt = addNumberField(
            ctx,
            root,
            "Short-form cooldown (seconds, default 60 = 1 min)",
            getReelsCooldownSeconds(ctx)
        );

        addSectionHeader(ctx, root, "Pause Block Rules (Per Block Group)");

        final CheckBox cbIntention = addCheck(
            ctx,
            root,
            "Require intention prompt before pausing a Block Group",
            isIntentionRequired(ctx)
        );

        TextView promptLabel = new TextView(ctx);
        promptLabel.setText("Intention prompt question");
        promptLabel.setTextColor(TEXT_SECONDARY);
        promptLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        promptLabel.setPadding(0, dp(ctx, 8), 0, dp(ctx, 4));
        root.addView(promptLabel);

        final EditText promptEt = new EditText(ctx);
        promptEt.setText(getIntentionPrompt(ctx));
        promptEt.setTextColor(TEXT_PRIMARY);
        promptEt.setHintTextColor(TEXT_SECONDARY);
        promptEt.setBackground(roundedBox(BG_CARD, OUTLINE_GRAY, dp(ctx, 8), dp(ctx, 1)));
        int ep = dp(ctx, 10);
        promptEt.setPadding(ep, ep, ep, ep);
        root.addView(promptEt);

        final EditText pauseCdMinEt = addNumberField(
            ctx,
            root,
            "Cooldown between pauses (minutes, 0 = off)",
            getPauseCooldownMinutes(ctx)
        );
        final EditText minWaitSecEt = addNumberField(
            ctx,
            root,
            "Custom min pause wait override (seconds, 0 = use block group setting)",
            getCustomWaitOverrideSeconds(ctx)
        );

        AlertDialog dialog = new AlertDialog.Builder(ctx)
            .setTitle("Block Rules")
            .setView(scroll)
            .setPositiveButton("Save", (d, w) -> {
                int maxPlays = parseIntSafe(maxPlaysEt.getText().toString(), 1, 1, 10);
                int cdSec = parseIntSafe(cooldownSecEt.getText().toString(), 60, 10, 3600);
                int pauseCdMin = parseIntSafe(pauseCdMinEt.getText().toString(), 0, 0, 1440);
                int minWaitSec = parseIntSafe(minWaitSecEt.getText().toString(), 0, 0, 600);
                String pText = promptEt.getText().toString().trim();
                if (pText.isEmpty()) pText = "Why do you need to pause this block right now?";

                prefs(ctx).edit()
                    .putInt(KEY_REELS_MAX_PLAYS, maxPlays)
                    .putInt(KEY_REELS_COOLDOWN_SEC, cdSec)
                    .putBoolean(KEY_REQUIRE_INTENTION, cbIntention.isChecked())
                    .putString(KEY_INTENTION_PROMPT, pText)
                    .putInt(KEY_PAUSE_COOLDOWN_MIN, pauseCdMin)
                    .putInt(KEY_CUSTOM_WAIT_SEC, minWaitSec)
                    .apply();

                Toast.makeText(ctx, "Rules saved", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Cancel", null)
            .create();

        dialog.setOnShowListener(d -> styleDialog(ctx, dialog));
        dialog.show();
    }

    private static void addSectionHeader(Context ctx, LinearLayout parent, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(TEXT_PRIMARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setPadding(0, dp(ctx, 10), 0, dp(ctx, 6));
        parent.addView(tv);
    }

    private static CheckBox addCheck(Context ctx, LinearLayout parent, String label, boolean checked) {
        CheckBox cb = new CheckBox(ctx);
        cb.setText(label);
        cb.setChecked(checked);
        cb.setTextColor(TEXT_PRIMARY);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cb.setPadding(dp(ctx, 4), dp(ctx, 6), 0, dp(ctx, 6));
        parent.addView(cb);
        return cb;
    }

    private static EditText addNumberField(Context ctx, LinearLayout parent, String label, int value) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setPadding(0, dp(ctx, 8), 0, dp(ctx, 4));
        parent.addView(tv);

        EditText et = new EditText(ctx);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(value));
        et.setTextColor(TEXT_PRIMARY);
        et.setBackground(roundedBox(BG_CARD, OUTLINE_GRAY, dp(ctx, 8), dp(ctx, 1)));
        int ep = dp(ctx, 10);
        et.setPadding(ep, ep, ep, ep);
        et.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        parent.addView(et);
        return et;
    }

    private static int parseIntSafe(String raw, int def, int min, int max) {
        try {
            int v = Integer.parseInt(raw.trim());
            if (v < min) return min;
            if (v > max) return max;
            return v;
        } catch (Exception e) {
            return def;
        }
    }

    private static void styleDialog(Context ctx, AlertDialog dialog) {
        UiThemeHelper.styleDialog(ctx, dialog);
    }

    private static GradientDrawable roundedBox(int fillColor, int strokeColor, int radiusPx, int strokePx) {
        return UiThemeHelper.roundedBox(fillColor, strokeColor, radiusPx, strokePx);
    }

    private static int dp(Context ctx, int dp) {
        return UiThemeHelper.dp(ctx, dp);
    }
}
