package com.rahat.cashle;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CalendarActivity extends AppCompatActivity {

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    DbHelper db;
    Fmt fmt;
    Calendar currentMonth;
    String selectedDate;
    TextView monthLabel;
    LinearLayout gridContainer;
    TextView dayHeader;
    LinearLayout dayTxList;
    Map<String, DbHelper.Currency> currencies = new HashMap<>();
    Map<Long, DbHelper.Account> accounts = new HashMap<>();

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        db = new DbHelper(this);
        fmt = new Fmt(this, db);

        currentMonth = Calendar.getInstance();
        currentMonth.set(Calendar.DAY_OF_MONTH, 1);
        selectedDate = DbHelper.today();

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
        title.setText(R.string.title_calendar);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        // Month switcher (< December 2026 >)
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(24), dp(8), dp(24), dp(12));

        TextView prev = new TextView(this);
        prev.setText("‹");
        prev.setTextSize(26);
        prev.setPadding(dp(12), dp(4), dp(16), dp(4));
        prev.setOnClickListener(
                v -> {
                    currentMonth.add(Calendar.MONTH, -1);
                    render();
                });

        monthLabel = new TextView(this);
        monthLabel.setTextSize(17);
        monthLabel.setTypeface(null, Typeface.BOLD);
        monthLabel.setGravity(Gravity.CENTER);

        TextView next = new TextView(this);
        next.setText("›");
        next.setTextSize(26);
        next.setPadding(dp(16), dp(4), dp(12), dp(4));
        next.setOnClickListener(
                v -> {
                    currentMonth.add(Calendar.MONTH, 1);
                    render();
                });

        nav.addView(prev);
        nav.addView(monthLabel, new LinearLayout.LayoutParams(0, WRAP, 1f));
        nav.addView(next);
        root.addView(nav);

        // Weekday headers (Mon - Sun)
        LinearLayout weekRow = new LinearLayout(this);
        weekRow.setPadding(dp(12), 0, dp(12), dp(6));
        String[] shortDays = new DateFormatSymbols(Locale.getDefault()).getShortWeekdays();
        int[] order = {
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY,
            Calendar.SUNDAY
        };
        for (int dayConst : order) {
            TextView d = new TextView(this);
            d.setText(shortDays[dayConst]);
            d.setTextSize(12);
            d.setAlpha(0.55f);
            d.setGravity(Gravity.CENTER);
            weekRow.addView(d, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        root.addView(weekRow);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        gridContainer = new LinearLayout(this);
        gridContainer.setOrientation(LinearLayout.VERTICAL);
        gridContainer.setPadding(dp(12), 0, dp(12), dp(16));
        content.addView(gridContainer);

        dayHeader = new TextView(this);
        dayHeader.setTextSize(14);
        dayHeader.setTypeface(null, Typeface.BOLD);
        dayHeader.setAlpha(0.7f);
        dayHeader.setPadding(dp(24), dp(12), dp(24), dp(8));
        content.addView(dayHeader);

        dayTxList = new LinearLayout(this);
        dayTxList.setOrientation(LinearLayout.VERTICAL);
        dayTxList.setPadding(dp(24), 0, dp(24), dp(24));
        content.addView(dayTxList);

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        setContentView(root);
        render();
    }

    void render() {
        currencies.clear();
        for (DbHelper.Currency c : db.getAllCurrencies()) currencies.put(c.code, c);
        accounts.clear();
        for (DbHelper.Account a : db.getAccounts(true)) accounts.put(a.id, a);

        String ym = new SimpleDateFormat("yyyy-MM", Locale.US).format(currentMonth.getTime());
        monthLabel.setText(
                new SimpleDateFormat("LLLL yyyy", Locale.getDefault())
                        .format(currentMonth.getTime()));

        Map<String, Double> dailyNet = db.getDailyNetForMonth(ym);
        String mainCode = db.getMainCurrency();
        DbHelper.Currency mainCur = currencies.get(mainCode);
        String mainSymbol = mainCur == null ? mainCode : mainCur.symbol;
        String todayIso = DbHelper.today();

        gridContainer.removeAllViews();

        Calendar cal = (Calendar) currentMonth.clone();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int firstDow = cal.get(Calendar.DAY_OF_WEEK); // Sun=1..Sat=7
        int offset = (firstDow == Calendar.SUNDAY) ? 6 : (firstDow - Calendar.MONDAY);
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

        int dayNum = 1;
        for (int row = 0; row < 6; row++) {
            if (dayNum > daysInMonth) break;
            LinearLayout week = new LinearLayout(this);
            for (int col = 0; col < 7; col++) {
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(2), dp(6), dp(2), dp(6));

                int cellIndex = row * 7 + col;
                if (cellIndex >= offset && dayNum <= daysInMonth) {
                    cal.set(Calendar.DAY_OF_MONTH, dayNum);
                    final String iso = DbHelper.dateOf(cal);
                    boolean isSelected = iso.equals(selectedDate);
                    boolean isToday = iso.equals(todayIso);

                    if (isSelected || isToday) {
                        GradientDrawable bg = new GradientDrawable();
                        bg.setCornerRadius(dp(10));
                        if (isSelected) {
                            bg.setColor(0x1F808080);
                            bg.setStroke(dp(1), 0x88808080);
                        } else {
                            bg.setStroke(dp(1), 0x44808080);
                        }
                        cell.setBackground(bg);
                    }

                    TextView numTv = new TextView(this);
                    numTv.setText(String.valueOf(dayNum));
                    numTv.setTextSize(15);
                    numTv.setGravity(Gravity.CENTER);
                    if (isSelected || isToday) numTv.setTypeface(null, Typeface.BOLD);
                    cell.addView(numTv);

                    Double net = dailyNet.get(iso);
                    TextView subTv = new TextView(this);
                    subTv.setTextSize(10);
                    subTv.setSingleLine(true);
                    subTv.setEllipsize(TextUtils.TruncateAt.END);
                    subTv.setGravity(Gravity.CENTER);
                    if (net != null && Math.abs(net) >= 0.005) {
                        subTv.setText(fmtMajor(Math.abs(net)) + mainSymbol);
                        subTv.setTextColor(net > 0 ? 0xFF43A047 : 0xFFE53935);
                    } else {
                        subTv.setText("·");
                        subTv.setAlpha(0.3f);
                    }
                    cell.addView(subTv);

                    cell.setOnClickListener(
                            v -> {
                                selectedDate = iso;
                                render();
                            });
                    dayNum++;
                }
                week.addView(cell, new LinearLayout.LayoutParams(0, dp(52), 1f));
            }
            gridContainer.addView(week);
        }

        renderDayDetails();
    }

    void renderDayDetails() {
        dayHeader.setText(
                selectedDate.equals(DbHelper.today())
                        ? getString(R.string.recent_today) + "  (" + selectedDate + ")"
                        : selectedDate);

        dayTxList.removeAllViews();
        List<DbHelper.Tx> txs = db.getTransactionsOn(selectedDate);
        if (txs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.cal_empty_day);
            empty.setTextSize(15);
            empty.setAlpha(0.55f);
            empty.setPadding(0, dp(8), 0, dp(8));
            dayTxList.addView(empty);
            return;
        }

        Map<Long, DbHelper.Debt> debts = new HashMap<>();
        for (DbHelper.Debt d : db.getDebts()) debts.put(d.id, d);

        for (DbHelper.Tx t : txs) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(8), 0, dp(8));

            TextView main = new TextView(this);
            main.setText(describe(t));
            main.setTextSize(17);
            main.setTextColor(colorOf(t.type));
            item.addView(main);

            String sub = subOf(t, debts);
            if (sub != null) {
                TextView detail = new TextView(this);
                detail.setText(sub);
                detail.setTextSize(13);
                detail.setAlpha(0.6f);
                item.addView(detail);
            }

            item.setOnClickListener(
                    v -> {
                        if (t.debtId > 0) {
                            new AlertDialog.Builder(this)
                                    .setMessage(R.string.cal_debt_linked)
                                    .setPositiveButton(android.R.string.ok, null)
                                    .show();
                            return;
                        }
                        String[] options = {
                            getString(R.string.tx_edit), getString(R.string.tx_delete)
                        };
                        new AlertDialog.Builder(this)
                                .setTitle(describe(t))
                                .setItems(
                                        options,
                                        (d, which) -> {
                                            if (which == 0) {
                                                android.content.Intent i =
                                                        new android.content.Intent(
                                                                this, AddTransactionActivity.class);
                                                i.putExtra(
                                                        AddTransactionActivity.EXTRA_EDIT_ID, t.id);
                                                startActivity(i);
                                            } else {
                                                new AlertDialog.Builder(this)
                                                        .setTitle(R.string.cal_delete)
                                                        .setMessage(describe(t))
                                                        .setPositiveButton(
                                                                R.string.cal_delete,
                                                                (d2, w2) -> {
                                                                    db.deleteTransaction(t.id);
                                                                    render();
                                                                })
                                                        .setNegativeButton(
                                                                android.R.string.cancel, null)
                                                        .show();
                                            }
                                        })
                                .show();
                    });

            dayTxList.addView(item);
        }
    }

    String fmtMajor(double v) {
        if (fmt.from(Fmt.Surface.CALENDAR) > 0 || Math.abs(v) < 1) {
            return fmt.amount(v, Fmt.Surface.CALENDAR);
        }
        if (Math.abs(v - Math.round(v)) < 0.005) {
            return String.format(Locale.getDefault(), "%,d", Math.round(v));
        }
        return String.format(Locale.getDefault(), "%,.1f", v);
    }

    String money(long minor, String code) {
        DbHelper.Currency c = currencies.get(code);
        String sym = c == null ? code : c.symbol;
        return fmt.amount(minor,Fmt.Surface.TRANSACTIONS) + " " + sym;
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
                return 0xFF1E88E5;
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

    String subOf(DbHelper.Tx t, Map<Long, DbHelper.Debt> debts) {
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

    @Override
    protected void onResume() {
        super.onResume();
        if (gridContainer != null) render();
    }
}
