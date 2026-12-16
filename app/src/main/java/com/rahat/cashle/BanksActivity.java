package com.rahat.cashle;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

public class BanksActivity extends AppCompatActivity {

    interface NameHandler { void on(String name); }

    DbHelper db;
    LinearLayout list;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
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
        title.setText(R.string.title_banks);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        render();
    }

    void render() {
        list.removeAllViews();
        for (DbHelper.Account a : db.getAccounts(true)) {
            TextView row = new TextView(this);
            String name = a.isCash ? getString(R.string.cash) : a.name;
            row.setText(a.archived ? name + "  (" + getString(R.string.archived_tag) + ")" : name);
            row.setTextSize(18);
            row.setAlpha(a.archived ? 0.5f : 1f);
            row.setPadding(dp(32), dp(18), dp(32), dp(18));
            if (!a.isCash) row.setOnClickListener(v -> showOptions(a));
            list.addView(row);
        }
        TextView add = new TextView(this);
        add.setText("+  " + getString(R.string.add_bank));
        add.setTextSize(18);
        add.setPadding(dp(32), dp(24), dp(32), dp(18));
        add.setOnClickListener(
                v ->
                        askName(
                                "",
                                name -> {
                                    db.addAccount(name, false);
                                    render();
                                }));
        list.addView(add);
    }

    String holdings(Map<String, Long> held) {
        Map<String, String> symbols = new HashMap<>();
        for (DbHelper.Currency c : db.getAllCurrencies()) symbols.put(c.code, c.symbol);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : held.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            String symbol = symbols.get(e.getKey());
            sb.append(BigDecimal.valueOf(e.getValue(), 2).stripTrailingZeros().toPlainString())
                    .append(' ')
                    .append(symbol == null ? e.getKey() : symbol);
        }
        return sb.toString();
    }

    void showOptions(DbHelper.Account a) {
        String[] items = {
            getString(R.string.rename), getString(a.archived ? R.string.restore : R.string.archive)
        };
        new AlertDialog.Builder(this)
                .setTitle(a.name)
                .setItems(
                        items,
                        (d, which) -> {
                            if (which == 0) {
                                askName(
                                        a.name,
                                        name -> {
                                            db.renameAccount(a.id, name);
                                            render();
                                        });
                            } else if (a.archived) {
                                db.setAccountArchived(a.id, false);
                                render();
                            } else {
                                Map<String, Long> held = db.getAccountHoldings(a.id);
                                if (!held.isEmpty()) {
                                    new AlertDialog.Builder(this)
                                            .setTitle(R.string.archive)
                                            .setMessage(
                                                    getString(
                                                            R.string.archive_bank_blocked,
                                                            a.name,
                                                            holdings(held)))
                                            .setPositiveButton(android.R.string.ok, null)
                                            .show();
                                    return;
                                }
                                new AlertDialog.Builder(this)
                                        .setTitle(R.string.archive)
                                        .setMessage(getString(R.string.archive_bank_msg, a.name))
                                        .setPositiveButton(
                                                R.string.archive,
                                                (d2, w) -> {
                                                    db.setAccountArchived(a.id, true);
                                                    render();
                                                })
                                        .setNegativeButton(android.R.string.cancel, null)
                                        .show();
                            }
                        })
                .show();
    }

    boolean exists(String name) {
        for (DbHelper.Account a : db.getAccounts(true)) {
            String existing = a.isCash ? getString(R.string.cash) : a.name;
            if (existing.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    void askName(String initial, NameHandler handler) {
        EditText input = new EditText(this);
        input.setHint(R.string.bank_name);
        input.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(initial);

        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(
                input,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setView(box)
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            String name = input.getText().toString().trim();
                            if (name.isEmpty()) {
                                input.setError(getString(R.string.err_name));
                                input.requestFocus();
                            } else if (!name.equalsIgnoreCase(initial) && exists(name)) {
                                input.setError(getString(R.string.err_exists));
                                input.requestFocus();
                            } else {
                                dialog.dismiss();
                                handler.on(name);
                            }
                        });
    }
}
