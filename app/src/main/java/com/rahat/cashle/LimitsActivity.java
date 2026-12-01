package com.rahat.cashle;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import androidx.appcompat.app.AlertDialog;

public class LimitsActivity extends AppCompatActivity {

    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final String[] KEYS = {"daily_limit", "weekly_limit", "monthly_limit"};
    static final int[] LABELS = {R.string.daily, R.string.weekly, R.string.monthly};

    DbHelper db;
    String mainCode;
    String shownCode;
    List<DbHelper.Currency> active;
    Map<String, DbHelper.Currency> all = new HashMap<>();

    long[] limitMain = new long[3]; // derived on save, for main screen
    String[] amtText = {"", "", ""}; // exact amount the user typed
    String[] amtCur = new String[3]; // currency it was typed in
    String[] shownText = {"", "", ""};
    EditText[] fields = new EditText[3];
    TextView[] units = new TextView[3];

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        db = new DbHelper(this);

        mainCode = db.getMainCurrency();
        shownCode = mainCode;
        active = db.getCurrencies();
        for (DbHelper.Currency c : db.getAllCurrencies()) all.put(c.code, c);
        for (int i = 0; i < 3; i++) {
            amtText[i] = db.getSetting(KEYS[i] + "_amt", "");
            amtCur[i] = db.getSetting(KEYS[i] + "_cur", mainCode);
            if (amtText[i].isEmpty()) { // legacy value saved before this fix
                long old = Long.parseLong(db.getSetting(KEYS[i], "0"));
                if (old > 0) {
                    amtText[i] = fmt(old / 100.0);
                    amtCur[i] = mainCode;
                }
            }
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Top bar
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
        title.setText(R.string.title_limits);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        // One row per limit: label, amount field, tappable currency symbol
        for (int i = 0; i < 3; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(32), dp(12), dp(32), dp(12));

            TextView label = new TextView(this);
            label.setText(LABELS[i]);
            label.setTextSize(18);
            row.addView(label, new LinearLayout.LayoutParams(dp(110), WRAP));

            EditText field = new EditText(this);
            field.setHint(R.string.limit_hint);
            field.setTextSize(18);
            field.setGravity(Gravity.END);
            field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            fields[i] = field;
            row.addView(field, new LinearLayout.LayoutParams(0, WRAP, 1f));

            TextView unit = new TextView(this);
            unit.setTextSize(18);
            unit.setPadding(dp(16), dp(8), 0, dp(8));
            unit.setOnClickListener(v -> chooseCurrency());
            units[i] = unit;
            row.addView(unit);

            root.addView(row);
        }

        Button save = new Button(this);
        save.setText(R.string.save);
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP);
        lp.setMargins(dp(32), dp(24), dp(32), 0);
        root.addView(save, lp);

        setContentView(root);
        show();
    }

    String symbolOf(String code) {
        DbHelper.Currency c = all.get(code);
        return c == null ? code : c.symbol;
    }

    // Main-currency units per 1 unit of the shown currency
    double rateOf(String code) {
        if (code.equals(mainCode)) return 1.0;
        DbHelper.Currency c = all.get(code);
        return c == null ? 1.0 : c.rateToTry;
    }

    String fmt(double v) {
        return BigDecimal.valueOf(v)
                .setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    double parse(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    void show() {
        for (int i = 0; i < 3; i++) {
            String text;
            if (amtText[i].isEmpty()) text = "";
            else if (amtCur[i].equals(shownCode)) text = amtText[i]; // exact, no conversion
            else text = fmt(parse(amtText[i]) * rateOf(amtCur[i]) / rateOf(shownCode));
            shownText[i] = text;
            fields[i].setText(text);
            units[i].setText(symbolOf(shownCode) + " ▾");
        }
    }

    void commit() {
        for (int i = 0; i < 3; i++) {
            String current = fields[i].getText().toString().trim();
            if (current.equals(shownText[i])) continue; // untouched: keep original
            double v = parse(current);
            amtText[i] = v <= 0 ? "" : fmt(v);
            amtCur[i] = shownCode;
        }
    }

    void chooseCurrency() {
        commit();
        String[] names = new String[active.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            DbHelper.Currency c = active.get(i);
            names[i] = c.symbol + "  " + c.code;
            if (c.code.equals(shownCode)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_currency)
                .setSingleChoiceItems(
                        names,
                        checked,
                        (d, which) -> {
                            shownCode = active.get(which).code;
                            show();
                            d.dismiss();
                        })
                .show();
    }

    void save() {
        commit();
        for (int i = 0; i < 3; i++) {
            limitMain[i] =
                    amtText[i].isEmpty()
                            ? 0
                            : Math.round(parse(amtText[i]) * rateOf(amtCur[i]) * 100);
            db.setSetting(KEYS[i], String.valueOf(limitMain[i]));
            db.setSetting(KEYS[i] + "_amt", amtText[i]);
            db.setSetting(KEYS[i] + "_cur", amtCur[i]);
        }
        Toast.makeText(this, R.string.limits_saved, Toast.LENGTH_SHORT).show();
        finish();
    }
}
