package com.rahat.cashle;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Playtest screen for number formats. Two preview cards (full numbers vs the K / M / B choices),
 * global options, and one row per place in the app so each can be set on its own.
 *
 * Every tap saves straight away and the screen redraws through the real Fmt class, so the
 * previews always show exactly what the app will do. "Custom" is not stored: it is simply the
 * state where the places do not all share the same threshold.
 */
public class NumberFormatActivity extends AppCompatActivity {

    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;

    // Preview values: one that starts to shorten at K, one at M, one at B
    static final double[] SAMPLES = {12500.50, 2450000, 10450000000.0};
    static final int[] FROMS = {3, 6, 9};
    static final int[] FROM_SUFFIX = {
        R.string.num_suffix_k, R.string.num_suffix_m, R.string.num_suffix_b
    };

    // Every place that shows money, with a realistic example for each
    static final Fmt.Surface[] SURFACES = {
        Fmt.Surface.NET_WORTH,
        Fmt.Surface.BARS,
        Fmt.Surface.TRANSACTIONS,
        Fmt.Surface.CALENDAR,
        Fmt.Surface.BALANCES,
        Fmt.Surface.RATES,
        Fmt.Surface.DEBTS
    };
    static final int[] SURFACE_LABELS = {
        R.string.numfmt_s_networth,
        R.string.numfmt_s_bars,
        R.string.numfmt_s_transactions,
        R.string.numfmt_s_calendar,
        R.string.numfmt_s_balances,
        R.string.numfmt_s_rates,
        R.string.numfmt_s_debts
    };
    static final double[] SURFACE_SAMPLES = {
        7629380.42, 12500.50, 2450000, 12500.50, 1706150.25, 2438227.51, 25000
    };

    DbHelper db;
    Fmt fmt;
    LinearLayout content;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    // The app's main color, for highlighting what is selected
    int accent() {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(androidx.appcompat.R.attr.colorPrimary, tv, true)) {
            return tv.data;
        }
        return 0xFF6650A4;
    }

    int tint() {
        return (accent() & 0x00FFFFFF) | 0x22000000;
    }

    // ---------- screen ----------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        db = new DbHelper(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(24), dp(16), dp(8));
        TextView back = new TextView(this);
        back.setText("←");
        back.setTextSize(24);
        back.setContentDescription(getString(R.string.back));
        back.setPadding(dp(8), dp(8), dp(24), dp(8));
        back.setOnClickListener(v -> finish());
        top.addView(back);
        TextView title = new TextView(this);
        title.setText(R.string.numfmt_title);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        setContentView(root);
        render();
    }

    // Draws everything from the saved settings. Called again after every tap.
    void render() {
        fmt = new Fmt(this, db);
        content.removeAllViews();
        int preset = commonThreshold();

        // --- preview cards ---
        addSection(R.string.numfmt_preview);
        LinearLayout cards = new LinearLayout(this);
        cards.setPadding(dp(20), 0, dp(20), 0);

        LinearLayout full = card(preset == 0, v -> applyAll(0));
        full.addView(small(getString(R.string.numfmt_off)));
        for (double sample : SAMPLES) {
            full.addView(valueRow(null, fmt.amountFrom(sample, 0), false, null));
        }
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, WRAP, 1f);
        left.setMarginEnd(dp(8));
        cards.addView(full, left);

        boolean shortSelected = preset == 3 || preset == 6 || preset == 9;
        LinearLayout shortened = card(shortSelected, null);
        shortened.addView(small(getString(R.string.numfmt_card_short)));
        for (int i = 0; i < FROMS.length; i++) {
            final int exp = FROMS[i];
            String label = getString(R.string.numfmt_from_row, getString(FROM_SUFFIX[i]));
            shortened.addView(
                    valueRow(
                            label,
                            fmt.amountFrom(SAMPLES[i], exp),
                            preset == exp,
                            v -> applyAll(exp)));
        }
        cards.addView(shortened, new LinearLayout.LayoutParams(0, WRAP, 1f));
        content.addView(cards);

        if (preset < 0) addCaption(R.string.numfmt_custom);

        // --- global options ---
        addSection(R.string.numfmt_options);
        addLabel(R.string.numfmt_decimals);
        LinearLayout decimalChips = chipRow();
        for (int d = 0; d <= 2; d++) {
            final int value = d;
            decimalChips.addView(
                    chip(
                            String.valueOf(d),
                            fmt.decimals() == d,
                            v -> {
                                db.setSetting(Fmt.KEY_COMPACT_DECIMALS, String.valueOf(value));
                                render();
                            }));
        }
        content.addView(decimalChips);

        addLabel(R.string.numfmt_tilde);
        LinearLayout tildeChips = chipRow();
        tildeChips.addView(
                chip(
                        getString(R.string.numfmt_on),
                        fmt.tilde(),
                        v -> {
                            db.setSetting(Fmt.KEY_TILDE, "1");
                            render();
                        }));
        tildeChips.addView(
                chip(
                        getString(R.string.numfmt_chip_off),
                        !fmt.tilde(),
                        v -> {
                            db.setSetting(Fmt.KEY_TILDE, "0");
                            render();
                        }));
        content.addView(tildeChips);

        // --- one row per place ---
        addSection(R.string.numfmt_surfaces);
        for (int i = 0; i < SURFACES.length; i++) {
            content.addView(surfaceRow(i));
        }

        Button reset = new Button(this);
        reset.setText(R.string.numfmt_reset);
        reset.setOnClickListener(
                v -> {
                    for (Fmt.Surface s : SURFACES) db.setSetting(Fmt.key(s), "0");
                    db.setSetting(Fmt.KEY_COMPACT_FROM, "0");
                    db.setSetting(Fmt.KEY_COMPACT_DECIMALS, "1");
                    db.setSetting(Fmt.KEY_TILDE, "1");
                    render();
                });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(MATCH, WRAP);
        rp.setMargins(dp(20), dp(24), dp(20), 0);
        content.addView(reset, rp);
    }

    // ---------- settings ----------

    // The threshold shared by every place, or -1 when they differ ("Custom")
    int commonThreshold() {
        int first = fmt.from(SURFACES[0]);
        for (Fmt.Surface s : SURFACES) if (fmt.from(s) != first) return -1;
        return first;
    }

    void applyAll(int exp) {
        for (Fmt.Surface s : SURFACES) db.setSetting(Fmt.key(s), String.valueOf(exp));
        db.setSetting(Fmt.KEY_COMPACT_FROM, String.valueOf(exp)); // keep the fallback in step
        render();
    }

    void setOne(Fmt.Surface s, int exp) {
        db.setSetting(Fmt.key(s), String.valueOf(exp));
        render();
    }

    // ---------- views ----------

    View surfaceRow(int index) {
        final Fmt.Surface surface = SURFACES[index];
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(20), dp(10), dp(20), dp(10));

        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText(SURFACE_LABELS[index]);
        label.setTextSize(16);
        line.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));

        String example =
                surface == Fmt.Surface.RATES
                        ? fmt.rateText(SURFACE_SAMPLES[index])
                        : fmt.amount(SURFACE_SAMPLES[index], surface);
        TextView preview = new TextView(this);
        preview.setText(example);
        preview.setTextSize(14);
        preview.setAlpha(0.7f);
        line.addView(preview);
        block.addView(line);

        LinearLayout chips = chipRow();
        chips.setPadding(0, dp(8), 0, 0);
        int current = fmt.from(surface);
        chips.addView(chip(getString(R.string.numfmt_chip_off), current == 0, v -> setOne(surface, 0)));
        for (int i = 0; i < FROMS.length; i++) {
            final int exp = FROMS[i];
            chips.addView(
                    chip(getString(FROM_SUFFIX[i]), current == exp, v -> setOne(surface, exp)));
        }
        block.addView(chips);
        return block;
    }

    LinearLayout card(boolean selected, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12), dp(14), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(selected ? 2 : 1), selected ? accent() : 0x55808080);
        c.setBackground(bg);
        if (click != null) c.setOnClickListener(click);
        return c;
    }

    TextView small(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTypeface(null, Typeface.BOLD);
        t.setAlpha(0.7f);
        t.setPadding(dp(8), 0, dp(8), dp(4));
        return t;
    }

    // One line in a preview card: optional label on the left, the number on the right
    View valueRow(String label, String value, boolean selected, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), dp(10), dp(8), dp(10));
        if (selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(tint());
            r.setBackground(bg);
        }
        if (label != null) {
            TextView l = new TextView(this);
            l.setText(label);
            l.setTextSize(13);
            l.setAlpha(0.7f);
            r.addView(l, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(16);
        v.setTypeface(null, Typeface.BOLD);
        r.addView(v);
        if (click != null) r.setOnClickListener(click);
        return r;
    }

    LinearLayout chipRow() {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(20), 0, dp(20), dp(4));
        return row;
    }

    TextView chip(String label, boolean selected, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(selected ? 2 : 1), selected ? accent() : 0x55808080);
        if (selected) bg.setColor(tint());
        t.setBackground(bg);
        if (selected) t.setTypeface(null, Typeface.BOLD);
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.setMarginEnd(dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    void addSection(int textRes) {
        TextView t = new TextView(this);
        t.setText(textRes);
        t.setTextSize(13);
        t.setAlpha(0.6f);
        t.setPadding(dp(24), dp(20), dp(24), dp(8));
        content.addView(t);
    }

    void addLabel(int textRes) {
        TextView t = new TextView(this);
        t.setText(textRes);
        t.setTextSize(16);
        t.setPadding(dp(24), dp(8), dp(24), dp(8));
        content.addView(t);
    }

    void addCaption(int textRes) {
        TextView t = new TextView(this);
        t.setText(textRes);
        t.setTextSize(13);
        t.setAlpha(0.6f);
        t.setPadding(dp(24), dp(10), dp(24), 0);
        content.addView(t);
    }
}
