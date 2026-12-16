package com.rahat.cashle;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.content.Intent;
import androidx.appcompat.app.AlertDialog;
import android.text.TextUtils;
import android.graphics.Paint;
import android.util.TypedValue;

public class MainActivity extends AppCompatActivity {

    DbHelper db;
    TextView total;
    LinearLayout bars;
    LinearLayout recent;
    Fmt fmt;

    List<DbHelper.Currency> currencies;
    Map<String, DbHelper.Currency> currencyMap = new HashMap<>();
    Map<Long, DbHelper.Account> accountMap = new HashMap<>();
    String mainCode = DbHelper.DEFAULT_MAIN_CURRENCY;
    String displayCode = DbHelper.DEFAULT_MAIN_CURRENCY;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    double rateOf(String code) {
        if (code.equals(mainCode)) return 1.0;
        DbHelper.Currency c = currencyMap.get(code);
        return (c == null || c.rate <= 0) ? 1.0 : c.rate;
    }
    
    //I've grown way too attached to this method, I won't delete it.''
    void soon() {
        Pop.show(this,R.string.coming_soon);
    }

    // 25000 -> "250", 25050 -> "250.50"
    String money(long minor) {
        return fmt.amount(minor, Fmt.Surface.TRANSACTIONS);
    }

    String symbol(String code) {
        DbHelper.Currency c = currencyMap.get(code);
        return c == null ? code : c.symbol;
    }

    String accountName(long id) {
        DbHelper.Account a = accountMap.get(id);
        if (a == null) return "?";
        return a.isCash ? getString(R.string.cash) : a.name;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        db = new DbHelper(this);
        total = findViewById(R.id.total);
        bars = findViewById(R.id.bars);
        recent = findViewById(R.id.recent);

        // Top bar
        findViewById(R.id.btn_settings)
                .setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.btn_calendar)
                .setOnClickListener(v -> startActivity(new Intent(this, CalendarActivity.class)));

        // Total pill and cards
        findViewById(R.id.pill_total)
                .setOnClickListener(v -> startActivity(new Intent(this, BalancesActivity.class)));
        findViewById(R.id.pill_total)
                .setOnLongClickListener(
                        v -> {
                            double value = db.getGrandTotal(displayCode);
                            new AlertDialog.Builder(this)
                                    .setTitle(R.string.numfmt_exact)
                                    .setMessage(fmt.full(value) + " " + symbol(displayCode))
                                    .setPositiveButton(android.R.string.ok, null)
                                    .show();
                            return true;
                        });
        findViewById(R.id.btn_unit).setOnClickListener(v -> chooseCurrency());
        findViewById(R.id.recent_card)
                .setOnClickListener(v -> startActivity(new Intent(this, HistoryActivity.class)));
        findViewById(R.id.btn_refresh_rates).setOnClickListener(v -> fetchRates());

        // Bottom row
        findViewById(R.id.btn_add)
                .setOnClickListener(
                        v -> startActivity(new Intent(this, AddTransactionActivity.class)));
        findViewById(R.id.btn_debts)
                .setOnClickListener(v -> startActivity(new Intent(this, DebtsActivity.class)));
        findViewById(R.id.btn_limits)
                .setOnClickListener(v -> startActivity(new Intent(this, LimitsActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    void refresh() {
         
        loadLookups();
        showTotal();
        showBars();
        showRecent();
        showRates();
    }

    void loadLookups() {
        fmt = new Fmt(this, db);
        currencies = db.getCurrencies();
        currencyMap.clear();
        for (DbHelper.Currency c : db.getAllCurrencies()) currencyMap.put(c.code, c);

        accountMap.clear();
        for (DbHelper.Account a : db.getAccounts(true)) accountMap.put(a.id, a);

        mainCode = db.getMainCurrency();
        displayCode = db.getSetting("display_currency", mainCode);
        boolean active = false;
        for (DbHelper.Currency c : currencies) if (c.code.equals(displayCode)) active = true;
        if (!active) displayCode = mainCode;
    }

    void showTotal() {
        double value = db.getGrandTotal(displayCode);
        fitTotal(total, fmt.amount(value, Fmt.Surface.NET_WORTH) + " " + symbol(displayCode));
    }

    // Shrinks the font until the text fits beside the ⇄ button
    void fitTotal(TextView tv, String text) {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float avail = dm.widthPixels - 180 * dm.density; // padding, pill inset, button
        Paint p = new Paint(tv.getPaint());
        float sp = 44;
        while (sp > 16) {
            p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm));
            if (p.measureText(text) <= avail) break;
            sp -= 1;
        }
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setText(text);
    }

    void chooseCurrency() {
        String[] names = new String[currencies.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            DbHelper.Currency c = currencies.get(i);
            names[i] = c.symbol + "  " + c.code;
            if (c.code.equals(displayCode)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_currency)
                .setSingleChoiceItems(
                        names,
                        checked,
                        (d, which) -> {
                            displayCode = currencies.get(which).code;
                            db.setSetting("display_currency", displayCode);
                            showTotal();
                            showBars();
                            showRates();
                            d.dismiss();
                        })
                .show();
    }

    void showBars() {
        bars.removeAllViews();

        String today = DbHelper.today();

        Calendar weekCal = Calendar.getInstance();
        weekCal.setFirstDayOfWeek(Calendar.MONDAY);
        weekCal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        String weekStart = DbHelper.dateOf(weekCal);

        Calendar monthCal = Calendar.getInstance();
        monthCal.set(Calendar.DAY_OF_MONTH, 1);
        String monthStart = DbHelper.dateOf(monthCal);

        addBar(R.string.daily, db.getSpentMain(today, today), "daily_limit");
        addBar(R.string.weekly, db.getSpentMain(weekStart, today), "weekly_limit");
        addBar(R.string.monthly, db.getSpentMain(monthStart, today), "monthly_limit");
    }

    void addBar(int label, double spentMain, String limitKey) {
        long limitMain = Long.parseLong(db.getSetting(limitKey, "0"));
        String amt = db.getSetting(limitKey + "_amt", "");
        String cur = db.getSetting(limitKey + "_cur", mainCode);
        double rate = rateOf(displayCode);

        double typed = 0;
        try {
            if (!amt.isEmpty()) typed = Double.parseDouble(amt);
        } catch (NumberFormatException ignored) {
        }

        double limitShown;
        if (typed > 0) {
            limitShown = cur.equals(displayCode) ? typed : typed * rateOf(cur) / rate;
        } else if (amt.isEmpty() && limitMain > 0) {
            limitShown = limitMain / 100.0 / rate; // legacy value saved before exact amounts
        } else {
            limitShown = 0;
        }

        double spentShown = spentMain / rate;
        int percent = limitShown > 0 ? (int) Math.min(100, spentShown * 100 / limitShown) : 0;

        View row = getLayoutInflater().inflate(R.layout.row_limit, bars, false);
        ((TextView) row.findViewById(R.id.limit_label)).setText(label);
        ((ProgressBar) row.findViewById(R.id.limit_bar)).setProgress(percent);
        String sym = symbol(displayCode);
        String valueText =
                limitShown > 0
                        ? fmt.amount(spentShown, Fmt.Surface.BARS)
                                + " / "
                                + fmt.amount(limitShown, Fmt.Surface.BARS)
                                + " "
                                + sym
                        : fmt.amount(spentShown, Fmt.Surface.BARS) + " " + sym;
        ((TextView) row.findViewById(R.id.limit_value)).setText(valueText);
        bars.addView(row);
    }

    void showRecent() {
        recent.removeAllViews();
        List<DbHelper.Tx> list = db.getRecent(5);

        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.no_transactions);
            empty.setTextSize(16);
            recent.addView(empty);
            return;
        }

        for (DbHelper.Tx t : list) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));

            TextView left = new TextView(this);
            left.setText(describe(t));
            left.setTextSize(16);
            left.setTextColor(colorOf(t.type));
            left.setSingleLine(true);
            left.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(
                    left,
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView date = new TextView(this);
            date.setText(shortDate(t.date));
            date.setTextSize(13);
            date.setAlpha(0.6f);
            date.setPadding(dp(12), 0, 0, 0);
            row.addView(date);

            recent.addView(row);
        }
    }

    String nowTimestamp() {
        return new java.text.SimpleDateFormat("dd/MM/yy hh:mm a", Locale.US)
                .format(new java.util.Date());
    }

    void showRates() {
        TextView anchor = findViewById(R.id.rates_anchor);
        TextView lastUpdate = findViewById(R.id.rates_last_update);
        LinearLayout list = findViewById(R.id.rates_list);
        list.removeAllViews();

        DbHelper.Currency active = currencyMap.get(displayCode);
        if (active == null || currencies.isEmpty()) {
            anchor.setText("");
            lastUpdate.setText(
                    getString(R.string.rates_last_update, getString(R.string.rates_never)));
            return;
        }

        String savedTime = db.getSetting("rates_last_update", "");
        if (savedTime.isEmpty()) savedTime = getString(R.string.rates_never);

        anchor.setText(active.code + " " + active.symbol);
        lastUpdate.setText(getString(R.string.rates_last_update, savedTime));

        double anchorRate = rateOf(displayCode);
        for (DbHelper.Currency c : currencies) {
            if (c.code.equals(displayCode)) continue;

            double relativeRate = rateOf(c.code) / anchorRate;

            TextView row = new TextView(this);
            row.setTextSize(18);
            row.setPadding(0, dp(4), 0, dp(4));
            row.setText(c.code + " " + c.symbol + " " + formatRate(relativeRate));
            list.addView(row);
        }
    }

    void fetchRates() {
        TextView btnRefresh = findViewById(R.id.btn_refresh_rates);
        btnRefresh.setEnabled(false);
        btnRefresh.setAlpha(0.4f);

        new Thread(
                        () -> {
                            try {
                                String base = mainCode;
                                java.net.URL url =
                                        new java.net.URL(
                                                "https://api.exchangerate.fun/latest?base=" + base);
                                java.net.HttpURLConnection conn =
                                        (java.net.HttpURLConnection) url.openConnection();
                                conn.setConnectTimeout(8000);
                                conn.setReadTimeout(8000);

                                java.io.BufferedReader reader =
                                        new java.io.BufferedReader(
                                                new java.io.InputStreamReader(
                                                        conn.getInputStream()));
                                StringBuilder sb = new StringBuilder();
                                String line;
                                while ((line = reader.readLine()) != null) sb.append(line);
                                reader.close();

                                org.json.JSONObject json = new org.json.JSONObject(sb.toString());
                                org.json.JSONObject rates = json.getJSONObject("rates");

                                long unixSec =
                                        json.optLong(
                                                "time_last_update_unix",
                                                json.optLong(
                                                        "timestamp",
                                                        System.currentTimeMillis() / 1000L));
                                String formattedTime = formatUnixTimestamp(unixSec);

                                // API gives 1 mainCode = X foreign currency; Cashle stores 1
                                // foreign = 1/X mainCode
                                for (DbHelper.Currency c : db.getAllCurrencies()) {
                                    if (c.code.equals(base)) {
                                        db.updateCurrencyRate(c.code, 1.0);
                                    } else if (rates.has(c.code)) {
                                        double apiRate = rates.getDouble(c.code);
                                        if (apiRate > 0) {
                                            db.updateCurrencyRate(c.code, 1.0 / apiRate);
                                        }
                                    }
                                }

                                db.setSetting("rates_last_update", formattedTime);
                                db.setSetting("rates_last_unix", String.valueOf(unixSec));

                                runOnUiThread(
                                        () -> {
                                            btnRefresh.setEnabled(true);
                                            btnRefresh.setAlpha(1.0f);
                                            refresh();
                                        });
                            } catch (Exception e) {
                                runOnUiThread(
                                        () -> {
                                            btnRefresh.setEnabled(true);
                                            btnRefresh.setAlpha(1.0f);
                                            Pop.show(this,R.string.rates_update_failed);
                                        });
                            }
                        })
                .start();
    }

    String formatUnixTimestamp(long unixSeconds) {
        java.util.Date date = new java.util.Date(unixSeconds * 1000L);
        return new java.text.SimpleDateFormat("dd/MM/yy hh:mm a", Locale.US).format(date);
    }

    String formatRate(double val) {
        return fmt.rateText(val);
    }

    String shortDate(String iso) {
        if (iso.equals(DbHelper.today())) return getString(R.string.recent_today);
        try {
            java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
            return new java.text.SimpleDateFormat("d MMM", Locale.ENGLISH).format(d);
        } catch (java.text.ParseException e) {
            return iso;
        }
    }

    String describe(DbHelper.Tx t) {
        String amount = money(t.amount) + " " + symbol(t.currency);
        switch (t.type) {
            case DbHelper.INCOME:
                return "+" + amount + "   " + accountName(t.accountId);
            case DbHelper.EXPENSE:
                return "-" + amount + "   " + accountName(t.accountId);
            case DbHelper.EXCHANGE:
                return amount
                        + " → "
                        + money(t.toAmount)
                        + " "
                        + symbol(t.toCurrency)
                        + "   "
                        + accountName(t.accountId);
            default:
                return amount
                        + "   "
                        + accountName(t.accountId)
                        + " → "
                        + accountName(t.toAccountId);
        }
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

}
