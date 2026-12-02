package com.rahat.cashle;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.drawerlayout.widget.DrawerLayout;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import androidx.appcompat.app.AlertDialog;

public class MainActivity extends AppCompatActivity {

    DbHelper db;
    DrawerLayout drawer;
    TextView total;
    LinearLayout bars;
    LinearLayout recent;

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
        return (c == null || c.rateToTry <= 0) ? 1.0 : c.rateToTry;
    }

    void soon() {
        Toast.makeText(this, R.string.coming_soon, Toast.LENGTH_SHORT).show();
    }

    static final String BUG_EMAIL = "rahatworks.dev@gmail.com";

    void addDivider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(0x66808080);
        parent.addView(
                line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
    }

    void addHeader(LinearLayout parent, int text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setAlpha(0.6f);
        t.setPadding(dp(32), dp(20), dp(32), dp(4));
        parent.addView(t);
    }

    void addItem(LinearLayout parent, int text, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(18);
        t.setPadding(dp(32), dp(18), dp(32), dp(18));
        t.setOnClickListener(click);
        parent.addView(t);
    }

    String playUrl() {
        return "https://play.google.com/store/apps/details?id=" + getPackageName();
    }

    void shareApp() {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text, playUrl()));
        startActivity(Intent.createChooser(i, getString(R.string.share_title)));
    }

    void rateApp() {
        try {
            startActivity(
                    new Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("market://details?id=" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(playUrl())));
            } catch (ActivityNotFoundException e2) {
                Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
            }
        }
    }

    void reportBug() {
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        String device = Build.MANUFACTURER + " " + Build.MODEL;

        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"));
        i.putExtra(Intent.EXTRA_EMAIL, new String[] {BUG_EMAIL});
        i.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.bug_subject));
        i.putExtra(
                Intent.EXTRA_TEXT,
                getString(R.string.bug_body, version, Build.VERSION.RELEASE, device));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
        }
    }

    // 25000 -> "250", 25050 -> "250.50"
    String money(long minor) {
        if (minor % 100 == 0) {
            return String.format(Locale.getDefault(), "%,d", minor / 100);
        }
        return String.format(Locale.getDefault(), "%,.2f", minor / 100.0);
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
        drawer = findViewById(R.id.drawer);
        total = findViewById(R.id.total);
        bars = findViewById(R.id.bars);
        recent = findViewById(R.id.recent);

        // Menu panel takes 60% of the screen width
        View panel = findViewById(R.id.menu_panel);
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.6f);
        panel.setLayoutParams(lp);

        // Menu
        LinearLayout menuList = findViewById(R.id.menu_list);

        addHeader(menuList, R.string.menu_manage);

        addItem(
                menuList,
                R.string.menu_add_transaction,
                v -> {
                    startActivity(new Intent(this, AddTransactionActivity.class));
                });
        addItem(
                menuList,
                R.string.menu_banks,
                v -> startActivity(new Intent(this, BanksActivity.class)));
        addItem(
                menuList,
                R.string.menu_currencies,
                v -> startActivity(new Intent(this, CurrenciesActivity.class)));
        addItem(
                menuList,
                R.string.menu_limits,
                v -> startActivity(new Intent(this, LimitsActivity.class)));
        addItem(
                menuList,
                R.string.menu_debts,
                v -> startActivity(new Intent(this, DebtsActivity.class)));

        addDivider(menuList);
        addHeader(menuList, R.string.menu_data);
        addItem(menuList, R.string.menu_backup, v -> soon());

        addDivider(menuList);
        addHeader(menuList, R.string.menu_settings);
        addItem(menuList, R.string.menu_language, v -> soon());
        addItem(menuList, R.string.menu_theme, v -> soon());
        addItem(menuList, R.string.menu_about, v -> soon());

        addDivider(menuList);
        addHeader(menuList, R.string.menu_community);
        addItem(menuList, R.string.menu_share, v -> shareApp());
        addItem(menuList, R.string.menu_rate, v -> rateApp());
        addItem(menuList, R.string.menu_bug, v -> reportBug());
        addItem(menuList, R.string.menu_coffee, v -> soon());

        // Buttons
        findViewById(R.id.btn_menu).setOnClickListener(v -> drawer.openDrawer(Gravity.END));
        findViewById(R.id.btn_calendar).setOnClickListener(v -> soon());
        findViewById(R.id.pill_total)
                .setOnClickListener(v -> startActivity(new Intent(this, BalancesActivity.class)));
        findViewById(R.id.btn_unit).setOnClickListener(v -> chooseCurrency());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (drawer != null && drawer.isDrawerOpen(Gravity.END)) {
            drawer.closeDrawer(Gravity.END, false);
        }
    }

    void refresh() {
        loadLookups();
        showTotal();
        showBars();
        showRecent();
    }

    void loadLookups() {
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
        total.setText(money(Math.round(value * 100)) + " " + symbol(displayCode));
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

        double limitShown;
        if (limitMain <= 0) limitShown = 0;
        else if (amt.isEmpty()) limitShown = limitMain / 100.0 / rate; // legacy value
        else if (cur.equals(displayCode)) limitShown = Double.parseDouble(amt);
        else limitShown = Double.parseDouble(amt) * rateOf(cur) / rate;

        double spentShown = spentMain / rate;
        int percent = limitShown > 0 ? (int) Math.min(100, spentShown * 100 / limitShown) : 0;

        View row = getLayoutInflater().inflate(R.layout.row_limit, bars, false);
        ((TextView) row.findViewById(R.id.limit_label)).setText(label);
        ((ProgressBar) row.findViewById(R.id.limit_bar)).setProgress(percent);
        String sym = symbol(displayCode);
        String valueText =
                limitShown > 0
                        ? money(Math.round(spentShown * 100))
                                + " / "
                                + money(Math.round(limitShown * 100))
                                + " "
                                + sym
                        : money(Math.round(spentShown * 100)) + " " + sym;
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
            TextView row = new TextView(this);
            row.setText(describe(t));
            row.setTextSize(18);
            row.setTextColor(colorOf(t.type));
            row.setPadding(0, dp(8), 0, dp(8));
            recent.addView(row);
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
