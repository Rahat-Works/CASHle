package com.rahat.cashle;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class BalancesActivity extends AppCompatActivity {

    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int HEAD_H = 40; // dp
    static final int ROW_H = 44; // dp
    static final int PAD = 6; // dp, left and right inside a cell
    static final int MIN_CUR_W = 40; // pinned left column
    static final int MIN_ACC_W = 72; // one account column
    static final int MIN_TOTAL_W = 88; // pinned right column
    static final float CELL_SP = 15;
    static final float HEAD_SP = 13;
    static final float SYMBOL_SP = 17;
    static final int SLIDE = 24; // dp the menu items travel
    static final int RED = 0xFFE53935;

    DbHelper db;
    Fmt fmt;
    ScrollView vertical;
    View scrim;
    View itemBanks;
    View itemCurrencies;
    boolean menuOpen;

    private final OnBackPressedCallback backCallback =
            new OnBackPressedCallback(false) {
                @Override
                public void handleOnBackPressed() {
                    closeMenu(true);
                }
            };

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    // ---------- table pieces ----------

    TextView cell(String text, int heightDp, int gravity, float sp) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(gravity | Gravity.CENTER_VERTICAL);
        t.setPadding(dp(PAD), 0, dp(PAD), 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(heightDp)));
        return t;
    }

    TextView header(String text, int gravity) {
        TextView t = cell(text, HEAD_H, gravity, HEAD_SP);
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    String cellText(long minor) {
        return minor == 0 ? "–" : fmt.amount(minor, Fmt.Surface.BALANCES);
    }

    TextView amount(long minor, boolean bold) {
        TextView t = cell(cellText(minor), ROW_H, Gravity.END, CELL_SP);
        if (minor == 0) t.setAlpha(0.4f);
        if (minor < 0) t.setTextColor(RED);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    // Width of the widest text plus padding, never below the minimum
    int widthFor(List<String> texts, float sp, boolean bold, int minDp) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(
                TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        float widest = 0;
        for (String s : texts) widest = Math.max(widest, p.measureText(s));
        return Math.max(dp(minDp), (int) Math.ceil(widest) + dp(2 * PAD));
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
        top.setPadding(dp(16), dp(24), dp(16), dp(16));
        TextView back = new TextView(this);
        back.setText("←");
        back.setTextSize(24);
        back.setContentDescription(getString(R.string.back));
        back.setPadding(dp(8), dp(8), dp(24), dp(8));
        back.setOnClickListener(v -> finish());
        top.addView(back);
        TextView title = new TextView(this);
        title.setText(R.string.title_balances);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        // The table is rebuilt in onResume, so it is fresh after managing banks or currencies
        vertical = new ScrollView(this);
        vertical.setClipToPadding(false);
        vertical.setPadding(0, 0, 0, dp(100)); // keep the last row clear of the button
        root.addView(vertical, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        // Everything sits on a stage so the manage button and its menu can float above
        FrameLayout stage = new FrameLayout(this);
        stage.addView(root, new FrameLayout.LayoutParams(MATCH, MATCH));

        scrim = new View(this);
        scrim.setBackgroundColor(0x66000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(v -> closeMenu(true));
        stage.addView(scrim, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout menuBox = new LinearLayout(this);
        menuBox.setOrientation(LinearLayout.VERTICAL);
        menuBox.setGravity(Gravity.CENTER_HORIZONTAL);
        itemBanks = menuItem(R.string.manage_banks, BanksActivity.class);
        itemCurrencies = menuItem(R.string.manage_currencies, CurrenciesActivity.class);
        menuBox.addView(itemBanks);
        menuBox.addView(itemCurrencies);

        ImageButton fab = new ImageButton(this);
        fab.setImageResource(R.drawable.ic_edit);
        fab.setBackgroundResource(R.drawable.bg_fab);
        fab.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fab.setPadding(dp(16), dp(16), dp(16), dp(16));
        fab.setElevation(dp(6));
        fab.setContentDescription(getString(R.string.balances_manage));
        fab.setOnClickListener(v -> toggleMenu());
        menuBox.addView(fab, new LinearLayout.LayoutParams(dp(56), dp(56)));

        FrameLayout.LayoutParams boxLp =
                new FrameLayout.LayoutParams(
                        WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        boxLp.bottomMargin = dp(24);
        stage.addView(menuBox, boxLp);

        setContentView(stage);
        getOnBackPressedDispatcher().addCallback(this, backCallback);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    void render() {
        fmt = new Fmt(this, db);
        List<DbHelper.Account> accounts = db.getAccounts(false);
        Map<String, Long> balances = db.getBalances();
        Map<String, Long> totals = db.getTotals();

        // Active currencies, plus removed ones that still hold money
        List<DbHelper.Currency> rows = new ArrayList<>();
        for (DbHelper.Currency c : db.getAllCurrencies()) {
            if (!c.archived || db.currencyHasBalance(c.code)) rows.add(c);
        }

        // Pinned left: currency symbols
        List<String> symbols = new ArrayList<>();
        LinearLayout left = column();
        left.addView(header("", Gravity.CENTER));
        for (DbHelper.Currency c : rows) {
            symbols.add(c.symbol);
            left.addView(cell(c.symbol, ROW_H, Gravity.CENTER, SYMBOL_SP));
        }
        int leftW = widthFor(symbols, SYMBOL_SP, false, MIN_CUR_W);

        // Sideways-scrolling middle: one column per account, each as wide as its widest text
        LinearLayout middle = new LinearLayout(this);
        for (DbHelper.Account a : accounts) {
            String name = a.isCash ? getString(R.string.cash) : a.name;
            List<String> texts = new ArrayList<>();
            LinearLayout col = column();
            col.addView(header(name, Gravity.END));
            for (DbHelper.Currency c : rows) {
                Long v = balances.get(DbHelper.key(a.id, c.code));
                long value = v == null ? 0 : v;
                texts.add(cellText(value));
                col.addView(amount(value, false));
            }
            int w =
                    Math.max(
                            widthFor(texts, CELL_SP, false, MIN_ACC_W),
                            widthFor(Collections.singletonList(name), HEAD_SP, true, MIN_ACC_W));
            middle.addView(col, new LinearLayout.LayoutParams(w, WRAP));
        }

        // Pinned right: totals
        String totalHeader = getString(R.string.balances_total);
        List<String> totalTexts = new ArrayList<>();
        LinearLayout right = column();
        right.addView(header(totalHeader, Gravity.END));
        for (DbHelper.Currency c : rows) {
            Long t = totals.get(c.code);
            long value = t == null ? 0 : t;
            totalTexts.add(cellText(value));
            right.addView(amount(value, true));
        }
        int rightW =
                Math.max(
                        widthFor(totalTexts, CELL_SP, true, MIN_TOTAL_W),
                        widthFor(
                                Collections.singletonList(totalHeader),
                                HEAD_SP,
                                true,
                                MIN_TOTAL_W));

        HorizontalScrollView sideways = new HorizontalScrollView(this);
        sideways.setHorizontalScrollBarEnabled(false);
        sideways.addView(middle);

        View divider = new View(this);
        divider.setBackgroundColor(0x44808080);

        LinearLayout table = new LinearLayout(this);
        table.addView(left, new LinearLayout.LayoutParams(leftW, WRAP));
        table.addView(sideways, new LinearLayout.LayoutParams(0, WRAP, 1f));
        table.addView(divider, new LinearLayout.LayoutParams(dp(1), MATCH));
        table.addView(right, new LinearLayout.LayoutParams(rightW, WRAP));

        vertical.removeAllViews();
        vertical.addView(table);
    }

    // ---------- manage button and its slide-up menu ----------

    TextView menuItem(int textRes, Class<?> target) {
        TextView t = new TextView(this);
        t.setText(textRes);
        t.setTextSize(16);
        t.setTypeface(null, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(24), dp(12), dp(24), dp(12));
        t.setBackground(pillBackground());
        t.setElevation(dp(4));
        t.setVisibility(View.GONE);
        t.setOnClickListener(
                v -> {
                    closeMenu(false); // close first, no animation, then open the next screen
                    startActivity(new Intent(this, target));
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.bottomMargin = dp(12);
        t.setLayoutParams(lp);
        return t;
    }

    // Solid pill in the screen's background color, with a thin outline and a tap ripple
    RippleDrawable pillBackground() {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.colorBackground, tv, true);
        boolean isColor =
                tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                        && tv.type <= TypedValue.TYPE_LAST_COLOR_INT;
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(isColor ? tv.data : 0xFFFFFFFF);
        shape.setCornerRadius(dp(24));
        shape.setStroke(dp(1), 0x88808080);
        return new RippleDrawable(ColorStateList.valueOf(0x33808080), shape, null);
    }

    void toggleMenu() {
        if (menuOpen) closeMenu(true);
        else openMenu();
    }

    void openMenu() {
        menuOpen = true;
        backCallback.setEnabled(true);

        scrim.animate().cancel();
        scrim.setAlpha(0f);
        scrim.setVisibility(View.VISIBLE);
        scrim.animate().alpha(1f).setDuration(150).start();

        // Only translation and alpha are animated, so it stays smooth
        long delay = 0;
        for (View item : new View[] {itemCurrencies, itemBanks}) {
            item.animate().cancel();
            item.setAlpha(0f);
            item.setTranslationY(dp(SLIDE));
            item.setVisibility(View.VISIBLE);
            item.animate()
                    .alpha(1f)
                    .translationY(0)
                    .setStartDelay(delay)
                    .setDuration(160)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            delay += 40;
        }
    }

    void closeMenu(boolean animate) {
        if (!menuOpen) return;
        menuOpen = false;
        backCallback.setEnabled(false);

        View[] items = {itemCurrencies, itemBanks};
        scrim.animate().cancel();
        for (View item : items) item.animate().cancel();

        if (!animate) {
            scrim.setVisibility(View.GONE);
            for (View item : items) item.setVisibility(View.GONE);
            return;
        }
        scrim.animate()
                .alpha(0f)
                .setDuration(120)
                .withEndAction(() -> scrim.setVisibility(View.GONE))
                .start();
        for (View item : items) {
            item.animate()
                    .alpha(0f)
                    .translationY(dp(SLIDE))
                    .setStartDelay(0)
                    .setDuration(120)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(() -> item.setVisibility(View.GONE))
                    .start();
        }
    }
}
