package com.rahat.cashle;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.math.MathContext;
import java.util.Locale;

public class CurrenciesActivity extends AppCompatActivity {

    DbHelper db;
    LinearLayout list;
    String mainCode = DbHelper.DEFAULT_MAIN_CURRENCY;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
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
        title.setText(R.string.title_currencies);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(
                scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        render();
    }

    String fmt(double rate) {
        if (rate == 0) return "0";
        return new BigDecimal(rate, new MathContext(4, RoundingMode.HALF_UP))
                .stripTrailingZeros()
                .toPlainString();
    }

    double parseRate(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    EditText field(int hint, int type) {
        return field(getString(hint), type);
    }

    EditText field(CharSequence hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        return e;
    }

    LinearLayout box(EditText... fields) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        for (EditText f : fields) box.addView(f);
        return box;
    }

    void render() {
        list.removeAllViews();
        mainCode = db.getMainCurrency();
        for (DbHelper.Currency c : db.getAllCurrencies()) {
            TextView row = new TextView(this);
            boolean isMain = c.code.equals(mainCode);
            String text = c.symbol + "  " + c.code;
            if (!isMain) text += "    1 = " + fmt(c.rate) + " " + mainCode;
            if (isMain) text += "  (" + getString(R.string.main_tag) + ")";
            if (c.archived) text += "  (" + getString(R.string.archived_tag) + ")";
            row.setText(text);
            row.setTextSize(18);
            row.setAlpha(c.archived ? 0.5f : 1f);
            row.setPadding(dp(32), dp(18), dp(32), dp(18));
            if (!isMain) row.setOnClickListener(v -> showOptions(c));
            list.addView(row);
        }
        TextView add = new TextView(this);
        add.setText("+  " + getString(R.string.add_currency));
        add.setTextSize(18);
        add.setPadding(dp(32), dp(24), dp(32), dp(18));
        add.setOnClickListener(v -> showAdd());
        list.addView(add);
    }

    void showOptions(DbHelper.Currency c) {
        String[] items =
                c.archived
                        ? new String[] {getString(R.string.edit_rate), getString(R.string.restore)}
                        : new String[] {
                            getString(R.string.edit_rate),
                            getString(R.string.set_as_main),
                            getString(R.string.archive)
                        };
        new AlertDialog.Builder(this)
                .setTitle(c.code)
                .setItems(
                        items,
                        (d, which) -> {
                            if (which == 0) {
                                editRate(c);
                            } else if (c.archived) {
                                db.setCurrencyArchived(c.code, false);
                                render();
                            } else if (which == 1) {
                                db.setMainCurrency(c.code);
                                render();
                            } else {
                                if (db.currencyHasBalance(c.code)) {
                                    new AlertDialog.Builder(this)
                                            .setTitle(R.string.archive)
                                            .setMessage(
                                                    getString(
                                                            R.string.archive_currency_blocked,
                                                            c.code))
                                            .setPositiveButton(android.R.string.ok, null)
                                            .show();
                                    return;
                                }
                                new AlertDialog.Builder(this)
                                        .setTitle(R.string.archive)
                                        .setMessage(
                                                getString(R.string.archive_currency_msg, c.code))
                                        .setPositiveButton(
                                                R.string.archive,
                                                (d2, w) -> {
                                                    db.setCurrencyArchived(c.code, true);
                                                    render();
                                                })
                                        .setNegativeButton(android.R.string.cancel, null)
                                        .show();
                            }
                        })
                .show();
    }

    void editRate(DbHelper.Currency c) {
        EditText rate =
                field(
                        getString(R.string.rate_hint, mainCode),
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final String original = fmt(c.rate);
        rate.setText(original);
        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle(c.code)
                        .setView(box(rate))
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            String text = rate.getText().toString().trim();
                            if (text.equals(original)) {
                                dialog.dismiss();
                                return;
                            }
                            double r = parseRate(text);
                            if (r <= 0) {
                                rate.setError(getString(R.string.err_currency));
                                rate.requestFocus();
                                return;
                            }
                            db.setRate(c.code, r);
                            dialog.dismiss();
                            render();
                        });
    }

    void showAdd() {
        EditText code =
                field(
                        R.string.currency_code,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        EditText symbol = field(R.string.currency_symbol, InputType.TYPE_CLASS_TEXT);
        EditText rate =
                field(
                        getString(R.string.rate_hint, mainCode),
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle(R.string.add_currency)
                        .setView(box(code, symbol, rate))
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            String c = code.getText().toString().trim().toUpperCase(Locale.ROOT);
                            String s = symbol.getText().toString().trim();
                            double r = parseRate(rate.getText().toString());
                            if (c.length() < 2) {
                                code.setError(getString(R.string.err_currency));
                                code.requestFocus();
                                return;
                            }
                            if (s.isEmpty()) {
                                symbol.setError(getString(R.string.err_currency));
                                symbol.requestFocus();
                                return;
                            }
                            if (r <= 0) {
                                rate.setError(getString(R.string.err_currency));
                                rate.requestFocus();
                                return;
                            }
                            for (DbHelper.Currency existing : db.getAllCurrencies()) {
                                if (existing.code.equals(c)) {
                                    code.setError(getString(R.string.err_exists));
                                    code.requestFocus();
                                    return;
                                }
                            }
                            db.addCurrency(c, s, r);
                            dialog.dismiss();
                            render();
                        });
    }
}
