package com.rahat.cashle;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class AddTransactionActivity extends AppCompatActivity {

    // Positions in the type dropdown (same order as R.array.transaction_types)
    static final int SPEND = 0;
    static final int RECEIVE = 1;
    static final int EXCHANGE = 2;
    static final int TRANSFER = 3;

    DbHelper db;
    List<DbHelper.Account> accounts;
    List<DbHelper.Account> toAccounts = new ArrayList<>();
    List<DbHelper.Currency> currencies;
    Calendar date = Calendar.getInstance();
    boolean updating = false;

    Spinner typeSpinner, accountSpinner, toSpinner, currencySpinner, getCurrencySpinner;
    TextView labelAccount, labelAmount, labelRate, labelFee;
    View groupTo, groupExchange, groupFee;
    EditText amount, rate, getAmount, fee, note;
    Button dateButton;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_add_transaction);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        db = new DbHelper(this);
        accounts = db.getAccounts(false);
        currencies = db.getCurrencies();

        typeSpinner = findViewById(R.id.type_spinner);
        accountSpinner = findViewById(R.id.account_spinner);
        toSpinner = findViewById(R.id.to_spinner);
        currencySpinner = findViewById(R.id.currency_spinner);
        getCurrencySpinner = findViewById(R.id.get_currency_spinner);
        labelAccount = findViewById(R.id.label_account);
        labelAmount = findViewById(R.id.label_amount);
        labelRate = findViewById(R.id.label_rate);
        labelFee = findViewById(R.id.label_fee);
        groupTo = findViewById(R.id.group_to);
        groupExchange = findViewById(R.id.group_exchange);
        groupFee = findViewById(R.id.group_fee);
        amount = findViewById(R.id.amount);
        rate = findViewById(R.id.rate);
        getAmount = findViewById(R.id.get_amount);
        fee = findViewById(R.id.fee);
        note = findViewById(R.id.note);
        dateButton = findViewById(R.id.date_button);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        // Dropdown contents
        setItems(typeSpinner, Arrays.asList(getResources().getStringArray(R.array.transaction_types)));
        setItems(accountSpinner, accountNames(accounts));
        List<String> currencyNames = new ArrayList<>();
        for (DbHelper.Currency c : currencies) currencyNames.add(c.code + " (" + c.symbol + ")");
        setItems(currencySpinner, currencyNames);
        setItems(getCurrencySpinner, currencyNames);
        if (currencies.size() > 1) getCurrencySpinner.setSelection(1);
        refreshToList();

        // Listeners
        onSelect(typeSpinner, this::onTypeChanged);
        onSelect(accountSpinner, () -> {
            refreshToList();
            updateFeeVisibility();
        });
        onSelect(currencySpinner, this::onCurrencyChanged);
        onSelect(getCurrencySpinner, this::onCurrencyChanged);

        onChange(amount, this::onGiveChanged);
        onChange(rate, this::recalcGet);
        onChange(getAmount, this::recalcRate);

        dateButton.setOnClickListener(v -> pickDate());
        findViewById(R.id.save).setOnClickListener(v -> save());

        showDate();
        onTypeChanged();
    }

    // ---------- small helpers ----------

    void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    void setItems(Spinner s, List<String> items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
    }

    List<String> accountNames(List<DbHelper.Account> list) {
        List<String> names = new ArrayList<>();
        for (DbHelper.Account a : list) names.add(a.isCash ? getString(R.string.cash) : a.name);
        return names;
    }

    void onSelect(Spinner s, Runnable r) {
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                r.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    void onChange(EditText e, Runnable r) {
        e.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!updating) r.run();
            }
        });
    }

    // Changes a field without triggering its own listeners
    void setSilently(EditText e, String text) {
        updating = true;
        e.setText(text);
        updating = false;
    }

    // Accepts "1234.50" and "1234,50". Returns null when empty or invalid.
    BigDecimal parse(EditText e) {
        String s = e.getText().toString().trim().replace(" ", "").replace(',', '.');
        if (s.isEmpty() || s.equals(".")) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    long minor(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValue();
    }

    String plain(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        return (s.signum() == 0 ? BigDecimal.ZERO : s).toPlainString();
    }

    // ---------- type and dropdown logic ----------

    int type() {
        return typeSpinner.getSelectedItemPosition();
    }

    void onTypeChanged() {
        int type = type();
        int accountLabel = R.string.label_from;
        if (type == RECEIVE) accountLabel = R.string.label_to;
        if (type == EXCHANGE) accountLabel = R.string.label_where;

        labelAccount.setText(accountLabel);
        labelAmount.setText(type == EXCHANGE ? R.string.label_give : R.string.label_amount);
        groupTo.setVisibility(type == TRANSFER ? View.VISIBLE : View.GONE);
        groupExchange.setVisibility(type == EXCHANGE ? View.VISIBLE : View.GONE);
        updateFeeVisibility();
        onCurrencyChanged();
    }

    // The "To" list hides the account chosen in "From"
    void refreshToList() {
        toAccounts.clear();
        int from = accountSpinner.getSelectedItemPosition();
        for (int i = 0; i < accounts.size(); i++) {
            if (i != from) toAccounts.add(accounts.get(i));
        }
        setItems(toSpinner, accountNames(toAccounts));
    }

    // The fee only exists for banks, exchange offices (cash) have it inside the rate
    void updateFeeVisibility() {
        boolean show = false;
        int pos = accountSpinner.getSelectedItemPosition();
        if (type() == EXCHANGE && pos >= 0) show = !accounts.get(pos).isCash;
        groupFee.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    // ---------- exchange math ----------

    DbHelper.Currency giveCurrency() {
        return currencies.get(currencySpinner.getSelectedItemPosition());
    }

    DbHelper.Currency receiveCurrency() {
        return currencies.get(getCurrencySpinner.getSelectedItemPosition());
    }

    boolean sameCurrency() {
        return giveCurrency().code.equals(receiveCurrency().code);
    }

    // The rate always reads "1 of the pricier currency = X of the cheaper one"
    boolean giveIsBase() {
        return giveCurrency().rateToTry >= receiveCurrency().rateToTry;
    }

    BigDecimal impliedRate(BigDecimal give, BigDecimal get) {
        return giveIsBase()
                ? get.divide(give, 4, RoundingMode.HALF_UP)
                : give.divide(get, 4, RoundingMode.HALF_UP);
    }

    void onCurrencyChanged() {
        if (currencies.isEmpty()) return;
        DbHelper.Currency give = giveCurrency();
        DbHelper.Currency get = receiveCurrency();
        boolean giveBase = giveIsBase();
        labelRate.setText(getString(R.string.rate_label,
                giveBase ? give.symbol : get.symbol,
                giveBase ? get.symbol : give.symbol));
        labelFee.setText(getString(R.string.fee_label, give.symbol));

        // The amounts are the ground truth, the rate is derived from them
        if (parse(amount) != null && parse(getAmount) != null) {
            recalcRate();
        } else {
            setSilently(rate, "");
        }
    }

    // Give amount changed: use the rate if there is one, otherwise work the rate out
    void onGiveChanged() {
        BigDecimal r = parse(rate);
        if (r != null && r.signum() > 0) recalcGet(); else recalcRate();
    }

    void recalcGet() {
        if (type() != EXCHANGE || sameCurrency()) return;
        BigDecimal give = parse(amount);
        BigDecimal r = parse(rate);
        if (give == null || r == null || give.signum() <= 0 || r.signum() <= 0) return;

        BigDecimal result = giveIsBase()
                ? give.multiply(r)
                : give.divide(r, 2, RoundingMode.HALF_UP);
        setSilently(getAmount, plain(result.setScale(2, RoundingMode.HALF_UP)));
    }

    void recalcRate() {
        if (type() != EXCHANGE || sameCurrency()) return;
        BigDecimal give = parse(amount);
        BigDecimal get = parse(getAmount);
        if (give == null || get == null || give.signum() <= 0 || get.signum() <= 0) return;
        setSilently(rate, plain(impliedRate(give, get)));
    }

    // ---------- date ----------

    void showDate() {
        dateButton.setText(DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
                .format(date.getTime()));
    }

    void pickDate() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            date.set(y, m, d);
            showDate();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).show();
    }

    // ---------- save ----------

    void save() {
        int accountPos = accountSpinner.getSelectedItemPosition();
        if (accountPos < 0) return;
        DbHelper.Account account = accounts.get(accountPos);

        BigDecimal amt = parse(amount);
        if (amt == null || minor(amt) <= 0) {
            toast(R.string.err_amount);
            return;
        }

        DbHelper.Tx t = new DbHelper.Tx();
        t.date = DbHelper.dateOf(date);
        t.accountId = account.id;
        t.amount = minor(amt);
        t.currency = giveCurrency().code;
        String text = note.getText().toString().trim();
        t.note = text.isEmpty() ? null : text;

        switch (type()) {
            case SPEND:
                t.type = DbHelper.EXPENSE;
                break;
            case RECEIVE:
                t.type = DbHelper.INCOME;
                break;
            case TRANSFER:
                if (toAccounts.isEmpty() || toSpinner.getSelectedItemPosition() < 0) {
                    toast(R.string.err_two_accounts);
                    return;
                }
                t.type = DbHelper.TRANSFER;
                t.toAccountId = toAccounts.get(toSpinner.getSelectedItemPosition()).id;
                break;
            default:
                if (!fillExchange(t, amt)) return;
        }

        db.addTransaction(t);
        toast(R.string.saved);
        finish();
    }

    boolean fillExchange(DbHelper.Tx t, BigDecimal give) {
        if (sameCurrency()) {
            toast(R.string.err_same_currency);
            return false;
        }
        BigDecimal get = parse(getAmount);
        if (get == null || minor(get) <= 0) {
            toast(R.string.err_get);
            return false;
        }
        BigDecimal r = parse(rate);
        if (r == null || r.signum() <= 0) r = impliedRate(give, get);

        t.type = DbHelper.EXCHANGE;
        t.toAmount = minor(get);
        t.toCurrency = receiveCurrency().code;
        t.rate = r.doubleValue();

        BigDecimal f = parse(fee);
        if (groupFee.getVisibility() == View.VISIBLE && f != null && f.signum() > 0) {
            t.fee = minor(f);
        }
        return true;
    }
}