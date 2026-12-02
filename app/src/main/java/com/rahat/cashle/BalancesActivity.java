package com.rahat.cashle;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class BalancesActivity extends AppCompatActivity {

    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int HEAD_H = 48; // dp
    static final int ROW_H = 56; // dp
    static final int CUR_W = 64; // pinned left column
    static final int ACC_W = 120; // one account column
    static final int TOTAL_W = 130; // pinned right column
    static final int RED = 0xFFE53935;

    DbHelper db;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    String money(long minor) {
        if (minor % 100 == 0) {
            return String.format(Locale.getDefault(), "%,d", minor / 100);
        }
        return String.format(Locale.getDefault(), "%,.2f", minor / 100.0);
    }

    TextView cell(String text, int heightDp, int gravity) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(gravity | Gravity.CENTER_VERTICAL);
        t.setPadding(dp(8), 0, dp(8), 0);
        t.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(heightDp)));
        return t;
    }

    TextView header(String text, int gravity) {
        TextView t = cell(text, HEAD_H, gravity);
        t.setTextSize(14);
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    TextView amount(long minor, boolean bold) {
        TextView t = cell(minor == 0 ? "–" : money(minor), ROW_H, Gravity.END);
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

        List<DbHelper.Account> accounts = db.getAccounts(false);
        Map<String, Long> balances = db.getBalances();
        Map<String, Long> totals = db.getTotals();

        // Active currencies, plus removed ones that still hold money
        List<DbHelper.Currency> rows = new ArrayList<>();
        for (DbHelper.Currency c : db.getAllCurrencies()) {
            Long t = totals.get(c.code);
            if (!c.archived || (t != null && t != 0)) rows.add(c);
        }

        // Pinned left: currency symbols
        LinearLayout left = column();
        left.addView(header("", Gravity.CENTER));
        for (DbHelper.Currency c : rows) {
            TextView t = cell(c.symbol, ROW_H, Gravity.CENTER);
            t.setTextSize(18);
            left.addView(t);
        }

        // Sideways-scrolling middle: one column per account
        LinearLayout middle = new LinearLayout(this);
        for (DbHelper.Account a : accounts) {
            LinearLayout col = column();
            col.addView(header(a.isCash ? getString(R.string.cash) : a.name, Gravity.END));
            for (DbHelper.Currency c : rows) {
                Long v = balances.get(DbHelper.key(a.id, c.code));
                col.addView(amount(v == null ? 0 : v, false));
            }
            middle.addView(col, new LinearLayout.LayoutParams(dp(ACC_W), WRAP));
        }

        // Pinned right: totals
        LinearLayout right = column();
        right.addView(header(getString(R.string.balances_total), Gravity.END));
        for (DbHelper.Currency c : db.getAllCurrencies()) {
            if (!c.archived || db.currencyHasBalance(c.code)) rows.add(c);
        }

        HorizontalScrollView sideways = new HorizontalScrollView(this);
        sideways.setHorizontalScrollBarEnabled(false);
        sideways.addView(middle);

        View divider = new View(this);
        divider.setBackgroundColor(0x44808080);

        LinearLayout table = new LinearLayout(this);
        table.addView(left, new LinearLayout.LayoutParams(dp(CUR_W), WRAP));
        table.addView(sideways, new LinearLayout.LayoutParams(0, WRAP, 1f));
        table.addView(divider, new LinearLayout.LayoutParams(dp(1), MATCH));
        table.addView(right, new LinearLayout.LayoutParams(dp(TOTAL_W), WRAP));

        ScrollView vertical = new ScrollView(this);
        vertical.addView(table);
        root.addView(vertical, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        setContentView(root);
    }
}
