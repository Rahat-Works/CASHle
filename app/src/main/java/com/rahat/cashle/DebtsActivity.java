package com.rahat.cashle;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DebtsActivity extends AppCompatActivity {

    

    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int GREEN = 0xFF43A047;
    static final int RED = 0xFFE53935;

    DbHelper db;
    Fmt fmt;
    LinearLayout list;
    Map<String, DbHelper.Currency> currencies = new HashMap<>();

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    void toast(int res) {
        Pop.show(this, res);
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
        title.setText(R.string.title_debts);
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

    // ---------- formatting ----------

    String money(long minor, String code) {
        DbHelper.Currency c = currencies.get(code);
        String symbol = c == null ? code : c.symbol;
        return fmt.amount(minor,Fmt.Surface.TRANSACTIONS) + " " + symbol;
    }

    String currencyLabel(String code) {
        DbHelper.Currency c = currencies.get(code);
        return c == null ? code : c.symbol + "  " + c.code;
    }

    String accountName(DbHelper.Account a) {
        return a.isCash ? getString(R.string.cash) : a.name;
    }

    double parse(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    String totals(List<DbHelper.Debt> items) {
        Map<String, Long> sum = new LinkedHashMap<>();
        for (DbHelper.Debt d : items) {
            Long old = sum.get(d.currency);
            sum.put(d.currency, (old == null ? 0 : old) + d.left());
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : sum.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(money(e.getValue(), e.getKey()));
        }
        return sb.toString();
    }

    // ---------- list ----------

    void render() {
        fmt = new Fmt(this, db);
        currencies.clear();
        for (DbHelper.Currency c : db.getAllCurrencies()) currencies.put(c.code, c);
        list.removeAllViews();

        TextView add = new TextView(this);
        add.setText("+  " + getString(R.string.add_debt));
        add.setTextSize(18);
        add.setPadding(dp(32), dp(8), dp(32), dp(18));
        add.setOnClickListener(v -> showAdd());
        list.addView(add);

        List<DbHelper.Debt> all = db.getDebts();
        if (all.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.debts_empty);
            empty.setTextSize(16);
            empty.setAlpha(0.6f);
            empty.setPadding(dp(32), dp(8), dp(32), dp(8));
            list.addView(empty);
            return;
        }

        List<DbHelper.Debt> toMe = new ArrayList<>();
        List<DbHelper.Debt> iOwe = new ArrayList<>();
        List<DbHelper.Debt> settled = new ArrayList<>();
        for (DbHelper.Debt d : all) {
            if (d.status != DbHelper.DEBT_OPEN) settled.add(d);
            else if (d.owedToMe) toMe.add(d);
            else iOwe.add(d);
        }
        section(R.string.debts_owed_to_me, toMe, true);
        section(R.string.debts_i_owe, iOwe, true);
        section(R.string.debts_settled, settled, false);
    }

    void section(int titleRes, List<DbHelper.Debt> items, boolean withTotals) {
        if (items.isEmpty()) return;
        TextView header = new TextView(this);
        String text = getString(titleRes);
        if (withTotals) text += "  ·  " + totals(items);
        header.setText(text);
        header.setTextSize(13);
        header.setAlpha(0.6f);
        header.setPadding(dp(32), dp(20), dp(32), dp(4));
        list.addView(header);
        for (DbHelper.Debt d : items) list.addView(row(d));
    }

    View row(DbHelper.Debt d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(32), dp(12), dp(32), dp(12));

        long shown = d.status == DbHelper.DEBT_PAID ? d.amount : d.left();
        String amount = money(shown, d.currency);
        TextView main = new TextView(this);
        main.setText(
                d.owedToMe
                        ? getString(R.string.debt_owes_me, d.person, amount)
                        : getString(R.string.debt_i_owe, d.person, amount));
        main.setTextSize(18);
        main.setTextColor(d.owedToMe ? GREEN : RED);
        row.addView(main);

        String sub = d.date;
        if (d.status == DbHelper.DEBT_OPEN && d.paid > 0) {
            sub = getString(R.string.debt_of, money(d.amount, d.currency)) + "  ·  " + sub;
        }
        if (d.note != null && !d.note.isEmpty()) sub += "  ·  " + d.note;
        TextView second = new TextView(this);
        second.setText(sub);
        second.setTextSize(13);
        second.setAlpha(0.6f);
        row.addView(second);

        if (d.status != DbHelper.DEBT_OPEN) row.setAlpha(0.5f);
        row.setOnClickListener(v -> showOptions(d));
        return row;
    }

    // ---------- row actions ----------

    void showOptions(DbHelper.Debt d) {
    boolean open = d.status == DbHelper.DEBT_OPEN;
    String[] items = open
            ? new String[]{getString(R.string.debt_record_payment),
                    getString(R.string.debt_write_off), getString(R.string.debt_delete)}
            : new String[]{getString(R.string.debt_delete)};

    new AlertDialog.Builder(this).setTitle(d.person).setItems(items, (dlg, which) -> {
        int action = open ? which : 2; // 0 payment, 1 write off, 2 delete
        if (action == 0) {
            showPayment(d);
        } else if (action == 1) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.debt_write_off)
                    .setMessage(R.string.debt_write_off_msg)
                    .setPositiveButton(R.string.debt_write_off, (d2, w) -> {
                        db.writeOffDebt(d.id);
                        render();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.debt_delete)
                    .setMessage(R.string.debt_delete_msg)
                    .setPositiveButton(R.string.debt_delete, (d2, w) -> {
                        db.deleteDebt(d.id);
                        render();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }
    }).show();
}

    void showPayment(DbHelper.Debt d) {
        List<DbHelper.Account> accounts = db.getAccounts(false);

        EditText amount =
                field(
                        R.string.debt_amount,
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setText(BigDecimal.valueOf(d.left(), 2).stripTrailingZeros().toPlainString());

        TextView accountLabel = new TextView(this);
        accountLabel.setText(R.string.debt_paid_account_q);
        accountLabel.setPadding(dp(4), dp(16), dp(4), 0);

        String[] names = new String[accounts.size() + 1];
        names[0] = getString(R.string.debt_account_no);
        for (int i = 0; i < accounts.size(); i++) names[i + 1] = accountName(accounts.get(i));
        Spinner account = spinner(names);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(amount);
        box.addView(accountLabel);
        box.addView(account);

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle(
                                getString(R.string.debt_record_payment)
                                        + " · "
                                        + money(d.left(), d.currency))
                        .setView(box)
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            long minor = Math.round(parse(amount.getText().toString()) * 100);
                            if (minor <= 0 || minor > d.left()) {
                                amount.setError(getString(R.string.debt_payment_err));
                                amount.requestFocus();
                                return;
                            }

                            int pos = account.getSelectedItemPosition();
                            db.payDebt(d, minor, pos == 0 ? 0 : accounts.get(pos - 1).id);
                            dialog.dismiss();
                            render();
                        });
    }

    // ---------- add form ----------

    EditText field(int hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        return e;
    }

    Spinner spinner(String... items) {
        Spinner s = new Spinner(this);
        s.setAdapter(
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        return s;
    }

    void pickCurrency(List<DbHelper.Currency> active, String[] holder, TextView label) {
        String[] names = new String[active.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            DbHelper.Currency c = active.get(i);
            names[i] = c.symbol + "  " + c.code;
            if (c.code.equals(holder[0])) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_currency)
                .setSingleChoiceItems(
                        names,
                        checked,
                        (d, which) -> {
                            holder[0] = active.get(which).code;
                            label.setText(names[which] + " ▾");
                            d.dismiss();
                        })
                .show();
    }

    void showAdd() {
        final String[] currencyCode = {db.getMainCurrency()};
        List<DbHelper.Currency> active = db.getCurrencies();
        List<DbHelper.Account> accounts = db.getAccounts(false);

        Spinner direction =
                spinner(getString(R.string.debt_dir_owes_me), getString(R.string.debt_dir_i_owe));
        EditText person =
                field(
                        R.string.debt_person,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText amount =
                field(
                        R.string.debt_amount,
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        TextView currency = new TextView(this);
        currency.setTextSize(18);
        currency.setPadding(dp(4), dp(12), dp(4), dp(12));
        currency.setText(currencyLabel(currencyCode[0]) + " ▾");
        currency.setOnClickListener(v -> pickCurrency(active, currencyCode, currency));

        EditText note = field(R.string.debt_note, InputType.TYPE_CLASS_TEXT);

        TextView accountLabel = new TextView(this);
        accountLabel.setText(R.string.debt_account_q);
        accountLabel.setPadding(dp(4), dp(16), dp(4), 0);
        String[] accountNames = new String[accounts.size() + 1];
        accountNames[0] = getString(R.string.debt_account_no);
        for (int i = 0; i < accounts.size(); i++)
            accountNames[i + 1] = accountName(accounts.get(i));
        Spinner account = spinner(accountNames);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(direction);
        box.addView(person);
        box.addView(amount);
        box.addView(currency);
        box.addView(note);
        box.addView(accountLabel);
        box.addView(account);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle(R.string.add_debt)
                        .setView(scroll)
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(android.R.string.cancel, null)
                        .create();
        dialog.show();

        // Own click handler so a mistake doesn't close the form and lose the input
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            String name = person.getText().toString().trim();
                            double value = parse(amount.getText().toString());
                            if (name.isEmpty()) {
                                person.setError(getString(R.string.debt_err));
                                person.requestFocus();
                                return;
                            }
                            if (value <= 0) {
                                amount.setError(getString(R.string.debt_err));
                                amount.requestFocus();
                                return;
                            }
                            if (value > 10_000_000_000_000.0) {
                                amount.setError(getString(R.string.err_too_big));
                                amount.requestFocus();
                                return;
                            }

                            DbHelper.Debt d = new DbHelper.Debt();
                            d.person = name;
                            d.owedToMe = direction.getSelectedItemPosition() == 0;
                            d.amount = Math.round(value * 100);
                            d.currency = currencyCode[0];
                            String n = note.getText().toString().trim();
                            d.note = n.isEmpty() ? null : n;
                            d.date = DbHelper.today();
                            int pos = account.getSelectedItemPosition();
                            db.addDebt(d, pos == 0 ? 0 : accounts.get(pos - 1).id);
                            dialog.dismiss();
                            render();
                        });
    }
}
