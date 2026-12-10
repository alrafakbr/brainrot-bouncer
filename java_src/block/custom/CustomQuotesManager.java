package block.custom;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class CustomQuotesManager {
    private static final String PREF_FILE = "custom_quotes_v1";
    private static final String KEY_QUOTES_JSON = "quotes_json";
    private static final String KEY_SELECTED_INDEX = "selected_index";
    private static final String KEY_RANDOM_MODE = "random_mode";

    private static final Random RANDOM = new Random();

    private CustomQuotesManager() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
    }

    private static SharedPreferences appDefaultPrefs(Context ctx) {
        return ctx.getSharedPreferences(ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE);
    }

    public static List<String> getSavedQuotes(Context ctx) {
        List<String> list = new ArrayList<>();
        SharedPreferences sp = prefs(ctx);
        String raw = sp.getString(KEY_QUOTES_JSON, "");
        if (!TextUtils.isEmpty(raw)) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String q = arr.optString(i, "").trim();
                    if (!q.isEmpty()) {
                        list.add(q);
                    }
                }
            } catch (Exception ignored) {}
        }
        if (list.isEmpty()) {
            // Migrate legacy single custom quote if user already had one
            String legacy = appDefaultPrefs(ctx).getString("pref_quotes_custom", "");
            if (legacy != null) {
                legacy = legacy.trim();
                if (!legacy.isEmpty()) {
                    list.add(legacy);
                    saveQuotes(ctx, list);
                }
            }
        }
        return list;
    }

    public static void saveQuotes(Context ctx, List<String> quotes) {
        JSONArray arr = new JSONArray();
        for (String q : quotes) {
            if (q != null && !q.trim().isEmpty()) {
                arr.put(q.trim());
            }
        }
        prefs(ctx).edit().putString(KEY_QUOTES_JSON, arr.toString()).apply();
        syncSummaryToDefaultPrefs(ctx, quotes);
    }

    private static void syncSummaryToDefaultPrefs(Context ctx, List<String> quotes) {
        String val = "";
        if (!quotes.isEmpty()) {
            int sel = prefs(ctx).getInt(KEY_SELECTED_INDEX, 0);
            if (sel < 0 || sel >= quotes.size()) sel = 0;
            val = quotes.get(sel);
        }
        appDefaultPrefs(ctx).edit().putString("pref_quotes_custom", val).apply();
    }

    public static boolean isRandomMode(Context ctx) {
        return prefs(ctx).getBoolean(KEY_RANDOM_MODE, true);
    }

    public static void setRandomMode(Context ctx, boolean random) {
        prefs(ctx).edit().putBoolean(KEY_RANDOM_MODE, random).apply();
    }

    public static int getSelectedIndex(Context ctx) {
        return prefs(ctx).getInt(KEY_SELECTED_INDEX, 0);
    }

    public static void setSelectedIndex(Context ctx, int idx) {
        prefs(ctx).edit().putInt(KEY_SELECTED_INDEX, idx).apply();
        syncSummaryToDefaultPrefs(ctx, getSavedQuotes(ctx));
    }

    public static String[] getActiveQuoteParts(Context ctx) {
        List<String> quotes = getSavedQuotes(ctx);
        if (quotes.isEmpty()) {
            return new String[]{"", ""};
        }
        String picked;
        if (isRandomMode(ctx) || quotes.size() == 1) {
            picked = quotes.get(RANDOM.nextInt(quotes.size()));
        } else {
            int idx = getSelectedIndex(ctx);
            if (idx < 0 || idx >= quotes.size()) idx = 0;
            picked = quotes.get(idx);
        }
        int tilde = picked.indexOf('~');
        if (tilde < 0) {
            return new String[]{picked.trim(), ""};
        }
        String text = picked.substring(0, tilde).trim();
        String author = picked.substring(tilde + 1).trim();
        return new String[]{text, author};
    }

    private static int dp(Context ctx, int v) {
        return UiThemeHelper.dp(ctx, v);
    }

    private static GradientDrawable roundedRect(int fill, int stroke, int radiusDp) {
        return UiThemeHelper.roundedBox(fill, stroke, radiusDp, stroke != 0 ? 2 : 0);
    }

    public static void openQuotesFromBn0(final Object bn0Obj) {
        android.app.Activity act = PauseConfigManager.getCurrentActivity();
        if (act == null) return;
        openQuotesManagerDialog(act, () -> {
            if (bn0Obj != null) {
                try {
                    bn0Obj.getClass().getMethod("f").invoke(bn0Obj);
                } catch (Exception ignored) {}
            }
        });
    }

    public static void openQuotesManagerDialog(final Context ctx, final Runnable onChanged) {
        try {
            LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(UiThemeHelper.BG_DARK);
            int pad = dp(ctx, 16);
            root.setPadding(pad, pad, pad, pad);

            TextView title = new TextView(ctx);
            title.setText("Saved Quotes");
            title.setTextColor(UiThemeHelper.TEXT_PRIMARY);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            title.setPadding(0, 0, 0, dp(ctx, 4));
            root.addView(title);

            TextView sub = new TextView(ctx);
            sub.setText("Only your saved quotes show on block screens.");
            sub.setTextColor(UiThemeHelper.TEXT_SECONDARY);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sub.setPadding(0, 0, 0, dp(ctx, 12));
            root.addView(sub);

            final EditText quoteInput = new EditText(ctx);
            quoteInput.setHint("Write quote...");
            quoteInput.setHintTextColor(UiThemeHelper.OUTLINE_GRAY);
            quoteInput.setTextColor(UiThemeHelper.TEXT_PRIMARY);
            quoteInput.setBackground(roundedRect(UiThemeHelper.BG_CARD, UiThemeHelper.OUTLINE_GRAY, dp(ctx, 6)));
            quoteInput.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
            root.addView(quoteInput);

            LinearLayout.LayoutParams lpAuthor = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpAuthor.topMargin = dp(ctx, 8);
            final EditText authorInput = new EditText(ctx);
            authorInput.setHint("Author (optional)");
            authorInput.setHintTextColor(UiThemeHelper.OUTLINE_GRAY);
            authorInput.setTextColor(UiThemeHelper.TEXT_PRIMARY);
            authorInput.setSingleLine(true);
            authorInput.setBackground(roundedRect(UiThemeHelper.BG_CARD, UiThemeHelper.OUTLINE_GRAY, dp(ctx, 6)));
            authorInput.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
            root.addView(authorInput, lpAuthor);

            LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpRow.topMargin = dp(ctx, 10);
            LinearLayout actionRow = new LinearLayout(ctx);
            actionRow.setOrientation(LinearLayout.HORIZONTAL);
            actionRow.setGravity(Gravity.CENTER_VERTICAL);

            final CheckBox randomCb = new CheckBox(ctx);
            randomCb.setText("Rotate randomly");
            randomCb.setTextColor(UiThemeHelper.TEXT_PRIMARY);
            randomCb.setChecked(isRandomMode(ctx));
            randomCb.setOnCheckedChangeListener((btn, checked) -> setRandomMode(ctx, checked));
            LinearLayout.LayoutParams lpCb = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            actionRow.addView(randomCb, lpCb);

            Button addBtn = new Button(ctx);
            addBtn.setText("Save");
            addBtn.setTextColor(UiThemeHelper.BG_DARK);
            addBtn.setBackground(roundedRect(UiThemeHelper.TEXT_PRIMARY, 0, dp(ctx, 6)));
            addBtn.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
            actionRow.addView(addBtn);
            root.addView(actionRow, lpRow);

            ScrollView scroll = new ScrollView(ctx);
            LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 260));
            lpScroll.topMargin = dp(ctx, 12);

            final LinearLayout listContainer = new LinearLayout(ctx);
            listContainer.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(listContainer);
            root.addView(scroll, lpScroll);

            final Runnable[] refreshHolder = new Runnable[1];
            refreshHolder[0] = () -> {
                listContainer.removeAllViews();
                List<String> quotes = getSavedQuotes(ctx);
                int selIdx = getSelectedIndex(ctx);
                if (quotes.isEmpty()) {
                    TextView empty = new TextView(ctx);
                    empty.setText("No saved quotes yet.");
                    empty.setTextColor(UiThemeHelper.TEXT_SECONDARY);
                    empty.setPadding(0, dp(ctx, 16), 0, dp(ctx, 16));
                    listContainer.addView(empty);
                    return;
                }
                for (int i = 0; i < quotes.size(); i++) {
                    final int idx = i;
                    String q = quotes.get(i);
                    LinearLayout card = new LinearLayout(ctx);
                    card.setOrientation(LinearLayout.HORIZONTAL);
                    card.setGravity(Gravity.CENTER_VERTICAL);
                    boolean isSelected = (!isRandomMode(ctx) && idx == selIdx);
                    card.setBackground(roundedRect(isSelected ? UiThemeHelper.BG_ELEVATED : UiThemeHelper.BG_CARD, isSelected ? UiThemeHelper.TEXT_PRIMARY : UiThemeHelper.OUTLINE_GRAY, dp(ctx, 6)));
                    card.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));

                    LinearLayout.LayoutParams lpCard = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lpCard.bottomMargin = dp(ctx, 8);

                    TextView tv = new TextView(ctx);
                    tv.setText((isSelected ? "[Active] " : "") + q);
                    tv.setTextColor(UiThemeHelper.TEXT_PRIMARY);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    tv.setOnClickListener(v -> {
                        setRandomMode(ctx, false);
                        randomCb.setChecked(false);
                        setSelectedIndex(ctx, idx);
                        refreshHolder[0].run();
                        if (onChanged != null) onChanged.run();
                    });
                    card.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView del = new TextView(ctx);
                    del.setText("Remove");
                    del.setTextColor(UiThemeHelper.TEXT_SECONDARY);
                    del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    del.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6));
                    del.setOnClickListener(v -> {
                        List<String> cur = getSavedQuotes(ctx);
                        if (idx >= 0 && idx < cur.size()) {
                            cur.remove(idx);
                            saveQuotes(ctx, cur);
                            refreshHolder[0].run();
                            if (onChanged != null) onChanged.run();
                        }
                    });
                    card.addView(del);
                    listContainer.addView(card, lpCard);
                }
            };

            addBtn.setOnClickListener(v -> {
                String q = quoteInput.getText().toString().trim();
                String a = authorInput.getText().toString().trim();
                if (q.isEmpty()) {
                    Toast.makeText(ctx, "Enter a quote first", Toast.LENGTH_SHORT).show();
                    return;
                }
                String combined = a.isEmpty() ? q : (q + " ~ " + a);
                List<String> cur = getSavedQuotes(ctx);
                cur.add(combined);
                saveQuotes(ctx, cur);
                setSelectedIndex(ctx, cur.size() - 1);
                quoteInput.setText("");
                authorInput.setText("");
                refreshHolder[0].run();
                if (onChanged != null) onChanged.run();
            });

            refreshHolder[0].run();

            AlertDialog dlg = new AlertDialog.Builder(ctx)
                .setView(root)
                .setNeutralButton("Rules", (d, w) -> PauseConfigManager.openControlCenterDialog(ctx))
                .setPositiveButton("Done", (d, w) -> {
                    if (onChanged != null) onChanged.run();
                })
                .create();
            dlg.show();
            UiThemeHelper.styleDialog(ctx, dlg);
        } catch (Exception e) {
            Toast.makeText(ctx, "Quote editor unavailable here", Toast.LENGTH_SHORT).show();
        }
    }
}
