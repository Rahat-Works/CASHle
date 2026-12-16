package com.rahat.cashle;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.app.DatePickerDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.content.Intent;

public class HistoryActivity extends AppCompatActivity {

    interface IntHandler {
        void on(int index);
    }

    static final int TYPE_HEADER = 0;
    static final int TYPE_TX = 1;
    // Same order as the transaction_types array: Spend, Receive, Exchange, Transfer
    static final String[] TYPES = {
        DbHelper.EXPENSE, DbHelper.INCOME, DbHelper.EXCHANGE, DbHelper.TRANSFER
    };

    DbHelper db;
    Map<String, DbHelper.Currency> currencies = new HashMap<>();
    Map<Long, DbHelper.Account> accounts = new HashMap<>();
    Map<Long, DbHelper.Debt> debts = new HashMap<>();

    List<DbHelper.Tx> all; // everything, newest first
    List<Object> items = new ArrayList<>(); // what the list shows: a String (date header) or a Tx

    int sortMode = 0; // 0 newest, 1 oldest, 2 largest, 3 smallest
    int rangeMode = 0; // index into history_ranges
    int typeMode = 0; // 0 = all types, otherwise TYPES[typeMode - 1]

    String[] sortLabels;
    String[] rangeLabels;
    String[] typeLabels;

    TextView sortChip;
    TextView rangeChip;
    TextView typeChip;
    TextView countView;
    TextView empty;
    Adapter adapter;
    Fmt fmt;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    // ---------- formatting ----------

    String money(long minor, String code) {
        DbHelper.Currency c = currencies.get(code);
        String sym = c == null ? code : c.symbol;
        return fmt.amount(minor, Fmt.Surface.TRANSACTIONS) + " " + sym;
    }

    String moneyFull(long minor, String code) {
        DbHelper.Currency c = currencies.get(code);
        return fmt.full(minor) + " " + (c == null ? code : c.symbol);
    }

    void showExact(DbHelper.Tx t) {
        String text = moneyFull(t.amount, t.currency);
        if (t.type.equals(DbHelper.EXCHANGE)) {
            text += " → " + moneyFull(t.toAmount, t.toCurrency);
        }
        if (t.fee > 0) text += "\n" + getString(R.string.tx_fee, moneyFull(t.fee, t.currency));
        new AlertDialog.Builder(this)
                .setTitle(R.string.numfmt_exact)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    String accName(long id) {
        DbHelper.Account a = accounts.get(id);
        if (a == null) return "";
        return a.isCash ? getString(R.string.cash) : a.name;
    }

    int colorOf(String type) {
        switch (type) {
            case DbHelper.INCOME:
                return 0xFF43A047;
            case DbHelper.EXPENSE:
                return 0xFFE53935;
            case DbHelper.EXCHANGE:
                return 0xFF3949AB;
            default:
                return 0xFF757575;
        }
    }

    String describe(DbHelper.Tx t) {
        switch (t.type) {
            case DbHelper.INCOME:
                return "+" + money(t.amount, t.currency) + "  " + accName(t.accountId);
            case DbHelper.EXPENSE:
                return "-" + money(t.amount, t.currency) + "  " + accName(t.accountId);
            case DbHelper.TRANSFER:
                return money(t.amount, t.currency)
                        + "  "
                        + accName(t.accountId)
                        + " → "
                        + accName(t.toAccountId);
            case DbHelper.EXCHANGE:
                return money(t.amount, t.currency)
                        + " → "
                        + money(t.toAmount, t.toCurrency)
                        + "  "
                        + accName(t.accountId);
            default:
                return money(t.amount, t.currency);
        }
    }

    String subOf(DbHelper.Tx t) {
        String text = null;
        DbHelper.Debt d = t.debtId > 0 ? debts.get(t.debtId) : null;
        if (d != null) {
            boolean out = t.type.equals(DbHelper.EXPENSE);
            text =
                    d.owedToMe
                            ? getString(
                                    out ? R.string.recent_lent : R.string.recent_paid_me, d.person)
                            : getString(
                                    out ? R.string.recent_paid_back : R.string.recent_borrowed,
                                    d.person);
        } else if (t.note != null && !t.note.isEmpty()) {
            text = t.note;
        }
        if (t.type.equals(DbHelper.EXCHANGE) && t.fee > 0) {
            String fee = getString(R.string.tx_fee, money(t.fee, t.currency));
            text = text == null ? fee : text + "  ·  " + fee;
        }
        return text;
    }

    String niceDate(String iso) {
        if (iso.equals(DbHelper.today())) return getString(R.string.recent_today);
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
            return DateFormat.getDateInstance(DateFormat.LONG, Locale.ENGLISH).format(date);
        } catch (ParseException e) {
            return iso;
        }
    }

    // ---------- sorting and filtering ----------

    // Amount converted to the main currency, so different currencies compare fairly
    double value(DbHelper.Tx t) {
        DbHelper.Currency c = currencies.get(t.currency);
        double rate = (c == null || c.rate <= 0) ? 1.0 : c.rate;
        return t.amount * rate;
    }

    // Oldest date to include, or null for "all time"
    String cutoff(int mode) {
        Calendar c = Calendar.getInstance();
        switch (mode) {
            case 1:
                c.add(Calendar.DAY_OF_YEAR, -6);
                break; // last 7 days, today included
            case 2:
                c.add(Calendar.DAY_OF_YEAR, -29);
                break; // last 30 days
            case 3:
                c.set(Calendar.DAY_OF_MONTH, 1);
                break; // this month
            case 4:
                c.add(Calendar.MONTH, -3);
                break;
            case 5:
                c.add(Calendar.YEAR, -1);
                break;
            default:
                return null;
        }
        return DbHelper.dateOf(c);
    }

    void rebuild() {
        String cutoff = cutoff(rangeMode);
        List<DbHelper.Tx> list = new ArrayList<>();
        for (DbHelper.Tx t : all) {
            if (typeMode > 0 && !t.type.equals(TYPES[typeMode - 1])) continue;
            if (cutoff != null && t.date.compareTo(cutoff) < 0) continue;
            list.add(t);
        }

        switch (sortMode) {
            case 1:
                Collections.sort(
                        list,
                        (a, b) -> {
                            int c = a.date.compareTo(b.date);
                            return c != 0 ? c : Long.compare(a.id, b.id);
                        });
                break;
            case 2:
                Collections.sort(list, (a, b) -> Double.compare(value(b), value(a)));
                break;
            case 3:
                Collections.sort(list, (a, b) -> Double.compare(value(a), value(b)));
                break;
            default:
                break; // newest first is already the order we load them in
        }

        items.clear();
        boolean byDate = sortMode <= 1;
        String lastDate = null;
        for (DbHelper.Tx t : list) {
            if (byDate && !t.date.equals(lastDate)) {
                items.add(t.date);
                lastDate = t.date;
            }
            items.add(t);
        }

        boolean filtered = rangeMode > 0 || typeMode > 0;
        empty.setText(filtered ? R.string.history_no_match : R.string.no_transactions);
        countView.setText(getString(R.string.history_count, list.size()));
        styleChip(sortChip, sortLabels[sortMode], sortMode != 0);
        styleChip(rangeChip, rangeLabels[rangeMode], rangeMode != 0);
        styleChip(typeChip, typeLabels[typeMode], typeMode != 0);
        adapter.notifyDataSetChanged();
    }

    // ---------- screen ----------

    TextView chip() {
        TextView t = new TextView(this);
        t.setTextSize(14);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), 0);
        t.setLayoutParams(lp);
        return t;
    }

    void styleChip(TextView t, String label, boolean active) {
        t.setText(label + " ▾");
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), active ? 0xAA808080 : 0x55808080);
        if (active) bg.setColor(0x22808080);
        t.setBackground(bg);
    }

    void choose(int titleRes, String[] labels, int current, IntHandler handler) {
        new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setSingleChoiceItems(
                        labels,
                        current,
                        (d, which) -> {
                            handler.on(which);
                            d.dismiss();
                        })
                .show();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        db = new DbHelper(this);
        fmt = new Fmt(this, db);

        for (DbHelper.Currency c : db.getAllCurrencies()) currencies.put(c.code, c);
        for (DbHelper.Account a : db.getAccounts(true)) accounts.put(a.id, a);
        for (DbHelper.Debt d : db.getDebts()) debts.put(d.id, d);
        all = db.getAllTransactions();

        sortLabels = getResources().getStringArray(R.array.history_sorts);
        rangeLabels = getResources().getStringArray(R.array.history_ranges);
        String[] types = getResources().getStringArray(R.array.transaction_types);
        typeLabels = new String[types.length + 1];
        typeLabels[0] = getString(R.string.history_all_types);
        System.arraycopy(types, 0, typeLabels, 1, types.length);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Top bar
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
        title.setText(R.string.title_history);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        // Chips: sort, time period, type
        sortChip = chip();
        rangeChip = chip();
        typeChip = chip();
        sortChip.setOnClickListener(
                v ->
                        choose(
                                R.string.history_sort,
                                sortLabels,
                                sortMode,
                                i -> {
                                    sortMode = i;
                                    rebuild();
                                }));
        rangeChip.setOnClickListener(
                v ->
                        choose(
                                R.string.history_filter_time,
                                rangeLabels,
                                rangeMode,
                                i -> {
                                    rangeMode = i;
                                    rebuild();
                                }));
        typeChip.setOnClickListener(
                v ->
                        choose(
                                R.string.history_filter_type,
                                typeLabels,
                                typeMode,
                                i -> {
                                    typeMode = i;
                                    rebuild();
                                }));

        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(dp(24), dp(4), dp(16), dp(4));
        chips.addView(sortChip);
        chips.addView(rangeChip);
        chips.addView(typeChip);
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips);
        root.addView(chipScroll);

        countView = new TextView(this);
        countView.setTextSize(13);
        countView.setAlpha(0.6f);
        countView.setPadding(dp(24), dp(4), dp(24), dp(4));
        root.addView(countView);

        empty = new TextView(this);
        empty.setTextSize(16);
        empty.setAlpha(0.6f);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(24), dp(48), dp(24), 0);
        root.addView(
                empty,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        adapter = new Adapter();
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setEmptyView(empty);
        list.setOnItemLongClickListener(
                (p, v, pos, id) -> {
                    Object o = items.get(pos);
                    if (!(o instanceof DbHelper.Tx)) return false;
                    showExact((DbHelper.Tx) o);
                    return true;
                });
        root.addView(
                list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) reload();
    }

    // ---------- tap a transaction: edit note / change date / delete ----------

    void reload() {
        fmt = new Fmt(this, db);
        all = db.getAllTransactions();
        rebuild();
    }

    void showTxMenu(DbHelper.Tx t) {
        if (t.debtId > 0) {
            showDebtTxMenu(t);
            return;
        }
        String[] options = {getString(R.string.tx_edit), getString(R.string.tx_delete)};
        new AlertDialog.Builder(this)
                .setTitle(describe(t))
                .setItems(
                        options,
                        (d, which) -> {
                            if (which == 0) {
                                Intent i = new Intent(this, AddTransactionActivity.class);
                                i.putExtra(AddTransactionActivity.EXTRA_EDIT_ID, t.id);
                                startActivity(i);
                            } else {
                                confirmDelete(t);
                            }
                        })
                .show();
    }

    void showDebtTxMenu(DbHelper.Tx t) {
        boolean linked = t.debtId > 0;
        String[] options = {
            getString(R.string.tx_edit_note),
            getString(R.string.tx_change_date),
            getString(linked ? R.string.tx_delete_debt : R.string.tx_delete)
        };
        new AlertDialog.Builder(this)
                .setTitle(describe(t))
                .setItems(
                        options,
                        (d, which) -> {
                            if (which == 0) editNote(t);
                            else if (which == 1) changeDate(t);
                            else if (linked) Pop.showLong(this, R.string.tx_delete_debt_hint);
                            else confirmDelete(t);
                        })
                .show();
    }

    void editNote(DbHelper.Tx t) {
        EditText input = new EditText(this);
        input.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setHint(R.string.tx_note_hint);
        if (t.note != null) {
            input.setText(t.note);
            input.setSelection(input.getText().length());
        }
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(
                input,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle(R.string.tx_edit_note)
                .setView(box)
                .setPositiveButton(
                        android.R.string.ok,
                        (d, w) -> {
                            db.updateTransactionNote(t.id, input.getText().toString());
                            reload();
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void changeDate(DbHelper.Tx t) {
        Calendar c = Calendar.getInstance();
        try {
            c.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(t.date));
        } catch (ParseException ignored) {
        }
        new DatePickerDialog(
                        this,
                        (view, y, m, day) -> {
                            Calendar picked = Calendar.getInstance();
                            picked.set(y, m, day);
                            db.updateTransactionDate(t.id, DbHelper.dateOf(picked));
                            reload();
                        },
                        c.get(Calendar.YEAR),
                        c.get(Calendar.MONTH),
                        c.get(Calendar.DAY_OF_MONTH))
                .show();
    }

    void confirmDelete(DbHelper.Tx t) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.tx_delete_title)
                .setMessage(getString(R.string.tx_delete_message, describe(t)))
                .setPositiveButton(
                        R.string.tx_delete,
                        (d, w) -> {
                            db.deleteTransaction(t.id);
                            reload();
                            Toast.makeText(this, R.string.tx_deleted, Toast.LENGTH_SHORT).show();
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int i) {
            return items.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int i) {
            return items.get(i) instanceof String ? TYPE_HEADER : TYPE_TX;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int i) {
            return items.get(i) instanceof DbHelper.Tx;
        }
        

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            Object o = items.get(i);
            if (o instanceof String) {
                TextView header = (TextView) convert;
                if (header == null) {
                    header = new TextView(HistoryActivity.this);
                    header.setTextSize(13);
                    header.setAlpha(0.7f);
                    header.setTypeface(null, Typeface.BOLD);
                    header.setPadding(dp(24), dp(16), dp(24), dp(4));
                }
                header.setText(niceDate((String) o));
                return header;
            }

            DbHelper.Tx t = (DbHelper.Tx) o;
            LinearLayout row = (LinearLayout) convert;
            if (row == null) {
                row = new LinearLayout(HistoryActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(24), dp(8), dp(24), dp(8));
                android.util.TypedValue tv = new android.util.TypedValue();
                getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
                row.setBackgroundResource(tv.resourceId);
                TextView main = new TextView(HistoryActivity.this);
                main.setTextSize(17);
                TextView detail = new TextView(HistoryActivity.this);
                detail.setTextSize(13);
                detail.setAlpha(0.6f);
                row.addView(main);
                row.addView(detail);
            }
            TextView main = (TextView) row.getChildAt(0);
            TextView detail = (TextView) row.getChildAt(1);
            main.setText(describe(t));
            main.setTextColor(colorOf(t.type));

            // Sorted by amount there are no date headers, so each row carries its own date
            String sub = subOf(t);
            String line =
                    sortMode >= 2 ? niceDate(t.date) + (sub != null ? "  ·  " + sub : "") : sub;
            detail.setVisibility(line == null ? View.GONE : View.VISIBLE);
            detail.setText(line);
            return row;
        }
    }
}
