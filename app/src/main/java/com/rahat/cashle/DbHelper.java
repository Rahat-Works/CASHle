package com.rahat.cashle;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "cashle.db";
    private static final int DB_VERSION = 6;

    // Adds sample accounts and transactions on the very first launch.
    // Set to false for an empty start (then clear the app's storage once).
    private static final boolean SEED_SAMPLE_DATA = false;

    public static final String INCOME = "INCOME";
    public static final String EXPENSE = "EXPENSE";
    public static final String EXCHANGE = "EXCHANGE";
    public static final String TRANSFER = "TRANSFER";
    public static final String DEFAULT_MAIN_CURRENCY = "TRY";
    public static final int DEBT_OPEN = 0;
    public static final int DEBT_PAID = 1;
    public static final int DEBT_WRITTEN_OFF = 2;

    private static final String CREATE_DEBTS =
            "CREATE TABLE debts ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " person TEXT NOT NULL, owed_to_me INTEGER NOT NULL, amount INTEGER NOT NULL,"
                    + " currency TEXT NOT NULL, note TEXT, date TEXT NOT NULL,"
                    + " status INTEGER NOT NULL DEFAULT 0, paid INTEGER NOT NULL DEFAULT 0)";

    public static class Account {
        public long id;
        public String name;
        public boolean isCash;
        public boolean archived;
    }

    public static class Currency {
        public String code;
        public String symbol;
        public double rate; // value of 1 unit in the MAIN currency (name is historical)
        public boolean archived;
    }

    public static class Tx {
        public long id;
        public String type;
        public String date; // yyyy-MM-dd
        public long accountId; // source account
        public long amount; // minor units (cents)
        public String currency;
        public long toAccountId; // TRANSFER only, otherwise 0
        public long toAmount; // EXCHANGE only, otherwise 0
        public String toCurrency; // EXCHANGE only, otherwise null
        public double rate; // EXCHANGE only: units of the cheaper currency per 1 of the pricier one
        public long fee; // EXCHANGE only: minor units, charged in `currency` on top of `amount`
        public String note;
        public long debtId; // links a transaction to a debt, otherwise 0
    }

    public static class Debt {
        public long id;
        public String person;
        public boolean owedToMe; // true: they owe me, false: I owe them
        public long amount; // minor units
        public String currency;
        public String note;
        public String date; // yyyy-MM-dd
        public int status; // DEBT_OPEN / DEBT_PAID / DEBT_WRITTEN_OFF
        public long paid; // minor units already paid back

        public long left() {
            return amount - paid;
        }
    }

    // Every transaction turned into signed changes per (account, currency)
    private static final String DELTAS =
            "SELECT account_id AS acc, currency AS cur, -(amount + COALESCE(fee, 0)) AS delta FROM transactions"
                    + " WHERE type IN ('EXPENSE','EXCHANGE','TRANSFER')"
                    + " UNION ALL SELECT account_id, currency, amount FROM transactions WHERE type = 'INCOME'"
                    + " UNION ALL SELECT account_id, to_currency, to_amount FROM transactions WHERE type = 'EXCHANGE'"
                    + " UNION ALL SELECT to_account_id, currency, amount FROM transactions WHERE type = 'TRANSFER'";

    public DbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                        + " name TEXT NOT NULL, is_cash INTEGER NOT NULL DEFAULT 0,"
                        + " archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL(
                "CREATE TABLE currencies (code TEXT PRIMARY KEY,"
                        + " symbol TEXT NOT NULL, rate REAL NOT NULL,"
                        + " archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL(
                "CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                        + " type TEXT NOT NULL, date TEXT NOT NULL, account_id INTEGER NOT NULL,"
                        + " amount INTEGER NOT NULL, currency TEXT NOT NULL,"
                        + " to_account_id INTEGER, to_amount INTEGER, to_currency TEXT, note TEXT,"
                        + " rate REAL, fee INTEGER, debt_id INTEGER)");
        db.execSQL("CREATE INDEX idx_tx_date ON transactions(date)");
        db.execSQL(
                "CREATE TABLE settings (setting_key TEXT PRIMARY KEY,"
                        + " setting_value TEXT NOT NULL)");
        db.execSQL(CREATE_DEBTS);
        seed(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN rate REAL");
            db.execSQL("ALTER TABLE transactions ADD COLUMN fee INTEGER");
        }

        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE currencies ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
        }

        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN debt_id INTEGER");
            db.execSQL(CREATE_DEBTS); // already includes the paid column
        } else if (oldVersion < 5) {
            db.execSQL("ALTER TABLE debts ADD COLUMN paid INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE currencies RENAME TO currencies_old");
            db.execSQL(
                    "CREATE TABLE currencies (code TEXT PRIMARY KEY,"
                            + " symbol TEXT NOT NULL, rate REAL NOT NULL,"
                            + " archived INTEGER NOT NULL DEFAULT 0)");
            db.execSQL(
                    "INSERT INTO currencies (code, symbol, rate, archived)"
                            + " SELECT code, symbol, rate_to_try, archived"
                            + " FROM currencies_old ORDER BY rowid");
            db.execSQL("DROP TABLE currencies_old");
        }
    }

    private void seed(SQLiteDatabase db) {
        insertCurrency(db, "TRY", "₺", 1.0);

        putSetting(db, "main_currency", DEFAULT_MAIN_CURRENCY);
        putSetting(db, "display_currency", DEFAULT_MAIN_CURRENCY);
        putSetting(db, "daily_limit", "0");
        putSetting(db, "weekly_limit", "0");
        putSetting(db, "monthly_limit", "0");

        long cash = insertAccount(db, "Cash", true);
        if (!SEED_SAMPLE_DATA) return;

        insertCurrency(db, "EUR", "€", 55.17); // placeholder rate
        insertCurrency(db, "USD", "$", 50.99); // placeholder rate

        putSetting(db, "main_currency", DEFAULT_MAIN_CURRENCY);
        putSetting(db, "display_currency", DEFAULT_MAIN_CURRENCY);
        putSetting(db, "daily_limit", "40000");
        putSetting(db, "weekly_limit", "280000");
        putSetting(db, "monthly_limit", "1200000");

        long bankA = insertAccount(db, "Bank A", false);
        long bankB = insertAccount(db, "Bank B", false);
        long bankC = insertAccount(db, "Bank C", false);

        insertTx(db, tx(INCOME, cash, 100000, "TRY", 0, 0, null, "Starting cash"));
        insertTx(db, tx(INCOME, bankB, 200000, "TRY", 0, 0, null, "Starting balance"));
        insertTx(db, tx(INCOME, bankC, 150000, "TRY", 0, 0, null, "Starting balance"));
        insertTx(db, tx(EXPENSE, cash, 25000, "TRY", 0, 0, null, "Lunch"));
        insertTx(db, tx(INCOME, bankA, 400000, "TRY", 0, 0, null, "Salary"));

        Tx exchange = tx(EXCHANGE, bankB, 55000, "TRY", 0, 1000, "EUR", "Bought euros");
        exchange.rate = 55.0;
        exchange.fee = 500;
        insertTx(db, exchange);

        insertTx(db, tx(TRANSFER, bankC, 20000, "TRY", cash, 0, null, "Cash withdrawal"));
    }

    // ---------- small helpers ----------

    public static String dateOf(Calendar cal) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    public static String today() {
        return dateOf(Calendar.getInstance());
    }

    public static String key(long accountId, String currency) {
        return accountId + ":" + currency;
    }

    private static Tx tx(
            String type,
            long account,
            long amount,
            String currency,
            long toAccount,
            long toAmount,
            String toCurrency,
            String note) {
        Tx t = new Tx();
        t.type = type;
        t.date = today();
        t.accountId = account;
        t.amount = amount;
        t.currency = currency;
        t.toAccountId = toAccount;
        t.toAmount = toAmount;
        t.toCurrency = toCurrency;
        t.note = note;
        return t;
    }

    private static long insertAccount(SQLiteDatabase db, String name, boolean isCash) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("is_cash", isCash ? 1 : 0);
        return db.insert("accounts", null, cv);
    }

    private static long insertCurrency(SQLiteDatabase db, String code, String symbol, double rate) {
        ContentValues cv = new ContentValues();
        cv.put("code", code);
        cv.put("symbol", symbol);
        cv.put("rate", rate);
        return db.insert("currencies", null, cv);
    }

    private static void putSetting(SQLiteDatabase db, String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("setting_key", key);
        cv.put("setting_value", value);
        db.insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private static ContentValues txValues(Tx t) {
        ContentValues cv = new ContentValues();
        cv.put("type", t.type);
        cv.put("date", t.date);
        cv.put("account_id", t.accountId);
        cv.put("amount", t.amount);
        cv.put("currency", t.currency);
        if (t.toAccountId != 0) cv.put("to_account_id", t.toAccountId);
        else cv.putNull("to_account_id");
        if (t.toCurrency != null) {
            cv.put("to_amount", t.toAmount);
            cv.put("to_currency", t.toCurrency);
        } else {
            cv.putNull("to_amount");
            cv.putNull("to_currency");
        }
        if (t.rate > 0) cv.put("rate", t.rate);
        else cv.putNull("rate");
        if (t.fee > 0) cv.put("fee", t.fee);
        else cv.putNull("fee");
        if (t.debtId > 0) cv.put("debt_id", t.debtId);
        else cv.putNull("debt_id");
        if (t.note != null) cv.put("note", t.note);
        else cv.putNull("note");
        return cv;
    }

    private static long insertTx(SQLiteDatabase db, Tx t) {
        return db.insert("transactions", null, txValues(t));
    }

    // Edits a transaction in place: same id, no delete and re-add
    public void updateTransaction(Tx t) {
        getWritableDatabase()
                .update("transactions", txValues(t), "id = ?", new String[] {String.valueOf(t.id)});
    }

    public Tx getTransaction(long id) {
        Cursor c =
                getReadableDatabase()
                        .query(
                                "transactions",
                                null,
                                "id = ?",
                                new String[] {String.valueOf(id)},
                                null,
                                null,
                                null);
        Tx t = c.moveToFirst() ? readTx(c) : null;
        c.close();
        return t;
    }

    private static Tx readTx(Cursor c) {
        Tx t = new Tx();
        t.id = c.getLong(c.getColumnIndexOrThrow("id"));
        t.type = c.getString(c.getColumnIndexOrThrow("type"));
        t.date = c.getString(c.getColumnIndexOrThrow("date"));
        t.accountId = c.getLong(c.getColumnIndexOrThrow("account_id"));
        t.amount = c.getLong(c.getColumnIndexOrThrow("amount"));
        t.currency = c.getString(c.getColumnIndexOrThrow("currency"));
        t.toAccountId = c.getLong(c.getColumnIndexOrThrow("to_account_id"));
        t.toAmount = c.getLong(c.getColumnIndexOrThrow("to_amount"));
        t.toCurrency = c.getString(c.getColumnIndexOrThrow("to_currency"));
        t.rate = c.getDouble(c.getColumnIndexOrThrow("rate"));
        t.fee = c.getLong(c.getColumnIndexOrThrow("fee"));
        t.note = c.getString(c.getColumnIndexOrThrow("note"));
        t.debtId = c.getLong(c.getColumnIndexOrThrow("debt_id"));
        return t;
    }

    // ---------- accounts ----------

    public long addAccount(String name, boolean isCash) {
        return insertAccount(getWritableDatabase(), name, isCash);
    }

    public void renameAccount(long id, String name) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        getWritableDatabase().update("accounts", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    // Archived accounts keep their history but disappear from balances
    public void archiveAccount(long id) {
        ContentValues cv = new ContentValues();
        cv.put("archived", 1);
        getWritableDatabase().update("accounts", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    public List<Account> getAccounts(boolean includeArchived) {
        List<Account> list = new ArrayList<>();
        String where = includeArchived ? null : "archived = 0";
        Cursor c =
                getReadableDatabase()
                        .query("accounts", null, where, null, null, null, "is_cash DESC, id ASC");
        while (c.moveToNext()) {
            Account a = new Account();
            a.id = c.getLong(c.getColumnIndexOrThrow("id"));
            a.name = c.getString(c.getColumnIndexOrThrow("name"));
            a.isCash = c.getInt(c.getColumnIndexOrThrow("is_cash")) == 1;
            a.archived = c.getInt(c.getColumnIndexOrThrow("archived")) == 1;
            list.add(a);
        }
        c.close();
        return list;
    }

    // ---------- currencies ----------

    public long addCurrency(String code, String symbol, double rate) {
        return insertCurrency(getWritableDatabase(), code, symbol, rate);
    }

    public void setRate(String code, double rate) {
        ContentValues cv = new ContentValues();
        cv.put("rate", rate);
        getWritableDatabase().update("currencies", cv, "code = ?", new String[] {code});
    }

    // Active currencies only (for pickers and the unit switch)
    public List<Currency> getCurrencies() {
        return queryCurrencies("archived = 0");
    }

    // Everything, including archived (for symbols and totals)
    public List<Currency> getAllCurrencies() {
        return queryCurrencies(null);
    }

    private List<Currency> queryCurrencies(String where) {
        List<Currency> list = new ArrayList<>();
        Cursor c =
                getReadableDatabase().query("currencies", null, where, null, null, null, "rowid");
        while (c.moveToNext()) {
            Currency cur = new Currency();
            cur.code = c.getString(c.getColumnIndexOrThrow("code"));
            cur.symbol = c.getString(c.getColumnIndexOrThrow("symbol"));
            cur.rate = c.getDouble(c.getColumnIndexOrThrow("rate"));
            cur.archived = c.getInt(c.getColumnIndexOrThrow("archived")) == 1;
            list.add(cur);
        }
        c.close();
        return list;
    }

    public void setCurrencyArchived(String code, boolean archived) {
        ContentValues cv = new ContentValues();
        cv.put("archived", archived ? 1 : 0);
        getWritableDatabase().update("currencies", cv, "code = ?", new String[] {code});
    }

    public void setAccountArchived(long id, boolean archived) {
        ContentValues cv = new ContentValues();
        cv.put("archived", archived ? 1 : 0);
        getWritableDatabase().update("accounts", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    // ---------- transactions ----------

    public long addTransaction(Tx t) {
        return insertTx(getWritableDatabase(), t);
    }

    public void deleteTransaction(long id) {
        getWritableDatabase().delete("transactions", "id = ?", new String[] {String.valueOf(id)});
    }

    // Empty note is stored as NULL
    public void updateTransactionNote(long id, String note) {
        ContentValues cv = new ContentValues();
        String n = note == null ? "" : note.trim();
        if (n.isEmpty()) cv.putNull("note");
        else cv.put("note", n);
        getWritableDatabase()
                .update("transactions", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    // date format: yyyy-MM-dd
    public void updateTransactionDate(long id, String date) {
        ContentValues cv = new ContentValues();
        cv.put("date", date);
        getWritableDatabase()
                .update("transactions", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    public List<Tx> getRecent(int limit) {
        List<Tx> list = new ArrayList<>();
        Cursor c =
                getReadableDatabase()
                        .query(
                                "transactions",
                                null,
                                null,
                                null,
                                null,
                                null,
                                "date DESC, id DESC",
                                String.valueOf(limit));
        while (c.moveToNext()) list.add(readTx(c));
        c.close();
        return list;
    }

    public List<Tx> getAllTransactions() {
        List<Tx> list = new ArrayList<>();
        Cursor c =
                getReadableDatabase()
                        .query("transactions", null, null, null, null, null, "date DESC, id DESC");
        while (c.moveToNext()) list.add(readTx(c));
        c.close();
        return list;
    }

    public List<Tx> getTransactionsOn(String date) {
        List<Tx> list = new ArrayList<>();
        Cursor c =
                getReadableDatabase()
                        .query(
                                "transactions",
                                null,
                                "date = ?",
                                new String[] {date},
                                null,
                                null,
                                "id DESC");
        while (c.moveToNext()) list.add(readTx(c));
        c.close();
        return list;
    }

    // ---------- balances ----------

    // Key: accountId:CURRENCY (see key()), value: minor units
    public Map<String, Long> getBalances() {
        Map<String, Long> map = new HashMap<>();
        String sql =
                "SELECT d.acc, d.cur, SUM(d.delta) FROM ("
                        + DELTAS
                        + ") d"
                        + " JOIN accounts a ON a.id = d.acc WHERE a.archived = 0"
                        + " GROUP BY d.acc, d.cur";
        Cursor c = getReadableDatabase().rawQuery(sql, null);
        while (c.moveToNext()) map.put(key(c.getLong(0), c.getString(1)), c.getLong(2));
        c.close();
        return map;
    }

    // Key: currency code, value: minor units across all active accounts
    public Map<String, Long> getTotals() {
        Map<String, Long> map = new HashMap<>();
        String sql =
                "SELECT d.cur, SUM(d.delta) FROM ("
                        + DELTAS
                        + ") d"
                        + " JOIN accounts a ON a.id = d.acc WHERE a.archived = 0 GROUP BY d.cur";
        Cursor c = getReadableDatabase().rawQuery(sql, null);
        while (c.moveToNext()) map.put(c.getString(0), c.getLong(1));
        c.close();
        return map;
    }

    // Everything converted into one currency, returned in major units (e.g. 1234.56)
    public double getGrandTotal(String displayCode) {
        Map<String, Currency> rates = new HashMap<>();
        for (Currency cur : getAllCurrencies()) rates.put(cur.code, cur);

        double tryValue = 0;
        for (Map.Entry<String, Long> e : getTotals().entrySet()) {
            Currency cur = rates.get(e.getKey());
            if (cur != null) tryValue += e.getValue() / 100.0 * cur.rate;
        }
        Currency target = rates.get(displayCode);
        return target == null ? tryValue : tryValue / target.rate;
    }

    // Spending between two dates (inclusive), converted to TRY, major units.
    // Counts expenses plus exchange fees.
    public double getSpentMain(String fromDate, String toDate) {
        String sql =
                "SELECT SUM((CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END"
                        + " + COALESCE(t.fee, 0)) * c.rate) / 100.0 FROM transactions t"
                        + " JOIN currencies c ON c.code = t.currency"
                        + " WHERE t.type IN ('EXPENSE','EXCHANGE') AND t.debt_id IS NULL AND t.date BETWEEN ? AND ?";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[] {fromDate, toDate});
        double sum = c.moveToFirst() ? c.getDouble(0) : 0;
        c.close();
        return sum;
    }

    // Key: yyyy-MM-dd, value: daily spending converted to main currency (major units), skipping
    // debts
    public Map<String, Double> getDailySpentForMonth(String yearMonth) {
        Map<String, Double> map = new HashMap<>();
        String sql =
                "SELECT t.date, SUM((CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE 0 END"
                        + " + COALESCE(t.fee, 0)) * c.rate) / 100.0"
                        + " FROM transactions t"
                        + " JOIN currencies c ON c.code = t.currency"
                        + " WHERE t.type IN ('EXPENSE','EXCHANGE') AND t.debt_id IS NULL"
                        + " AND t.date LIKE ?"
                        + " GROUP BY t.date";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[] {yearMonth + "%"});
        while (c.moveToNext()) map.put(c.getString(0), c.getDouble(1));
        c.close();
        return map;
    }

    // Key: yyyy-MM-dd, value: daily net change (income - expense - exchange fees) in main currency
    public Map<String, Double> getDailyNetForMonth(String yearMonth) {
        Map<String, Double> map = new HashMap<>();
        String sql =
                "SELECT t.date, SUM((CASE"
                        + " WHEN t.type = 'INCOME' THEN t.amount"
                        + " WHEN t.type = 'EXPENSE' THEN -t.amount"
                        + " WHEN t.type = 'EXCHANGE' THEN -COALESCE(t.fee, 0)"
                        + " ELSE 0 END) * c.rate) / 100.0"
                        + " FROM transactions t"
                        + " JOIN currencies c ON c.code = t.currency"
                        + " WHERE t.date LIKE ?"
                        + " GROUP BY t.date";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[] {yearMonth + "%"});
        while (c.moveToNext()) map.put(c.getString(0), c.getDouble(1));
        c.close();
        return map;
    }

    // Nonzero balances of one account, by currency (minor units)
    public Map<String, Long> getAccountHoldings(long accountId) {
        Map<String, Long> map = new HashMap<>();
        String sql =
                "SELECT d.cur, SUM(d.delta) FROM ("
                        + DELTAS
                        + ") d"
                        + " WHERE d.acc = ? GROUP BY d.cur HAVING SUM(d.delta) != 0";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[] {String.valueOf(accountId)});
        while (c.moveToNext()) map.put(c.getString(0), c.getLong(1));
        c.close();
        return map;
    }

    // True if any active account holds a nonzero amount of this currency
    public boolean currencyHasBalance(String code) {
        for (Map.Entry<String, Long> e : getBalances().entrySet()) {
            if (e.getKey().endsWith(":" + code) && e.getValue() != 0) return true;
        }
        return false;
    }

    // ---------- debts ----------

    private static Tx linkedTx(
            String type, long accountId, Debt d, long amount, String date, long debtId) {
        Tx t = tx(type, accountId, amount, d.currency, 0, 0, null, d.person);
        t.date = date;
        t.debtId = debtId;
        return t;
    }

    // accountId > 0: the money really moved, so a linked transaction is recorded too.
    public long addDebt(Debt d, long accountId) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("person", d.person);
            cv.put("owed_to_me", d.owedToMe ? 1 : 0);
            cv.put("amount", d.amount);
            cv.put("currency", d.currency);
            if (d.note != null) cv.put("note", d.note);
            else cv.putNull("note");
            cv.put("date", d.date);
            cv.put("status", DEBT_OPEN);
            long id = w.insert("debts", null, cv);
            if (accountId > 0) {
                // I lent money: it leaves my account. They lent me money: it enters it.
                insertTx(
                        w,
                        linkedTx(
                                d.owedToMe ? EXPENSE : INCOME, accountId, d, d.amount, d.date, id));
            }
            w.setTransactionSuccessful();
            return id;
        } finally {
            w.endTransaction();
        }
    }

    // Records a (partial) payment in minor units. accountId > 0: the money really moved.
    public void payDebt(Debt d, long amount, long accountId) {
        if (amount <= 0 || amount > d.left()) return;
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            long paid = d.paid + amount;
            ContentValues cv = new ContentValues();
            cv.put("paid", paid);
            if (paid >= d.amount) cv.put("status", DEBT_PAID);
            w.update("debts", cv, "id = ?", new String[] {String.valueOf(d.id)});
            if (accountId > 0) {
                // They paid me back: money enters my account. I paid them back: it leaves.
                insertTx(
                        w,
                        linkedTx(
                                d.owedToMe ? INCOME : EXPENSE,
                                accountId,
                                d,
                                amount,
                                today(),
                                d.id));
            }
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    // Whatever is still left is written off. Payments already made stay as they are.
    public void writeOffDebt(long id) {
        ContentValues cv = new ContentValues();
        cv.put("status", DEBT_WRITTEN_OFF);
        getWritableDatabase().update("debts", cv, "id = ?", new String[] {String.valueOf(id)});
    }

    // Removes the debt and every payment that was recorded for it
    public void deleteDebt(long id) {
        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            String[] arg = {String.valueOf(id)};
            w.delete("transactions", "debt_id = ?", arg);
            w.delete("debts", "id = ?", arg);
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }

    public List<Debt> getDebts() {
        List<Debt> list = new ArrayList<>();
        Cursor c =
                getReadableDatabase()
                        .query("debts", null, null, null, null, null, "date DESC, id DESC");
        while (c.moveToNext()) {
            Debt d = new Debt();
            d.id = c.getLong(c.getColumnIndexOrThrow("id"));
            d.person = c.getString(c.getColumnIndexOrThrow("person"));
            d.owedToMe = c.getInt(c.getColumnIndexOrThrow("owed_to_me")) == 1;
            d.amount = c.getLong(c.getColumnIndexOrThrow("amount"));
            d.currency = c.getString(c.getColumnIndexOrThrow("currency"));
            d.note = c.getString(c.getColumnIndexOrThrow("note"));
            d.date = c.getString(c.getColumnIndexOrThrow("date"));
            d.status = c.getInt(c.getColumnIndexOrThrow("status"));
            d.paid = c.getLong(c.getColumnIndexOrThrow("paid"));
            list.add(d);
        }
        c.close();
        return list;
    }

    // ---------- settings ----------

    public String getSetting(String key, String fallback) {
        Cursor c =
                getReadableDatabase()
                        .query(
                                "settings",
                                new String[] {"setting_value"},
                                "setting_key = ?",
                                new String[] {key},
                                null,
                                null,
                                null);
        String value = c.moveToFirst() ? c.getString(0) : fallback;
        c.close();
        return value;
    }

    public void setSetting(String key, String value) {
        putSetting(getWritableDatabase(), key, value);
    }

    public String getMainCurrency() {
        return getSetting("main_currency", DEFAULT_MAIN_CURRENCY);
    }

    public void updateCurrencyRate(String code, double rate) {
        ContentValues cv = new ContentValues();
        cv.put("rate", rate);
        getWritableDatabase().update("currencies", cv, "code = ?", new String[] {code});
    }

    // Makes `code` the main currency. All rates and limits are rebased so values stay the same.
    public void setMainCurrency(String code) {
        String oldMain = getMainCurrency();
        if (code.equals(oldMain)) return;

        double newRate = 0;
        List<Currency> all = getAllCurrencies();
        for (Currency c : all) if (c.code.equals(code)) newRate = c.rate;
        if (newRate <= 0) return;

        Map<String, Double> rebased = new HashMap<>();
        for (Currency c : all) {
            rebased.put(c.code, c.code.equals(code) ? 1.0 : c.rate / newRate);
        }

        SQLiteDatabase w = getWritableDatabase();
        w.beginTransaction();
        try {
            for (Map.Entry<String, Double> e : rebased.entrySet())
                setRate(e.getKey(), e.getValue());

            for (String key : new String[] {"daily_limit", "weekly_limit", "monthly_limit"}) {
                String amt = getSetting(key + "_amt", "");
                String cur = getSetting(key + "_cur", oldMain);
                if (amt.isEmpty()) { // legacy/seeded limit: treat as typed in the old main
                    long old = Long.parseLong(getSetting(key, "0"));
                    if (old <= 0) continue;
                    amt = String.valueOf(old / 100.0);
                    cur = oldMain;
                }
                Double r = rebased.get(cur);
                long minor = Math.round(Double.parseDouble(amt) * (r == null ? 1.0 : r) * 100);
                setSetting(key, String.valueOf(minor));
                setSetting(key + "_amt", amt);
                setSetting(key + "_cur", cur);
            }
            setSetting("main_currency", code);
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
    }
}
