package com.rahat.cashle;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Exports all user data to a JSON file and restores it again.
 *
 * <p>The tables and columns are NOT hardcoded: they are read from the live database schema
 * (sqlite_master and PRAGMA table_info). A new column or table is backed up automatically, and an
 * older backup still restores into a newer app (missing columns fall back to their DEFAULT).
 *
 * <p>Restore REPLACES everything: the file is validated first, then applied in one SQLite
 * transaction, so a bad file never leaves the database half-written.
 */
public final class BackupManager {

    // Bump when the file layout or the meaning of stored values changes (for example the
    // minor-unit scale of amounts), then convert old files in migrate().
    public static final int FORMAT = 1;

    private static final String APP_ID = "com.rahat.cashle";
    private static final int MAX_BYTES = 50 * 1024 * 1024;

    private static final String PREFS = "backup_prefs";
    private static final String KEY_LAST_BACKUP = "last_backup_at";
    private static final String KEY_FOLDER = "backup_folder_uri";

    // The one file every backup overwrites inside the chosen folder
    public static final String FILE_NAME = "cashle-backup.json";

    // A backup must contain these (an old backup may lack newer tables, never these).
    private static final String[] CORE_TABLES = {
        "accounts", "currencies", "transactions", "debts", "settings"
    };

    // Tables that are never backed up (e.g. a downloaded asset catalog or a rates cache).
    private static final String[] EXCLUDED_TABLES = {};

    /** An error that can be shown to the user (message is a string resource). */
    public static final class BackupException extends Exception {
        public final int messageRes;

        BackupException(int messageRes) {
            super("backup error");
            this.messageRes = messageRes;
        }
    }

    /** A parsed and validated backup, ready to be applied. */
    public static final class Backup {
        final Map<String, List<ContentValues>> rows = new LinkedHashMap<>();
        public String exportedAt = "";

        public int count(String table) {
            List<ContentValues> list = rows.get(table);
            return list == null ? 0 : list.size();
        }
    }

    // One column of the live schema
    private static final class Col {
        final String name;
        final char kind; // i = integer, r = real, t = text, ? = anything else
        final boolean notNull;
        final boolean pk;

        Col(String name, char kind, boolean notNull, boolean pk) {
            this.name = name;
            this.kind = kind;
            this.notNull = notNull;
            this.pk = pk;
        }
    }

    private BackupManager() {}

    // ---------- schema helpers ----------

    private static boolean contains(String[] list, String s) {
        for (String x : list) if (x.equals(s)) return true;
        return false;
    }

    // Every user table in the live database that belongs in a backup
    private static List<String> listTables(SQLiteDatabase db) {
        List<String> names = new ArrayList<>();
        Cursor c =
                db.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type = 'table'"
                                + " AND substr(name, 1, 7) != 'sqlite_'"
                                + " AND name != 'android_metadata' ORDER BY rowid",
                        null);
        try {
            while (c.moveToNext()) {
                String name = c.getString(0);
                if (!contains(EXCLUDED_TABLES, name)) names.add(name);
            }
        } finally {
            c.close();
        }
        return names;
    }

    private static List<Col> columns(SQLiteDatabase db, String table) {
        List<Col> cols = new ArrayList<>();
        Cursor c = db.rawQuery("PRAGMA table_info(\"" + table + "\")", null);
        try {
            while (c.moveToNext()) {
                cols.add(
                        new Col(
                                c.getString(1),
                                kindOf(c.getString(2)),
                                c.getInt(3) != 0,
                                c.getInt(5) > 0));
            }
        } finally {
            c.close();
        }
        return cols;
    }

    // Same rules SQLite itself uses to pick a column's affinity
    private static char kindOf(String declared) {
        String t = declared == null ? "" : declared.toUpperCase(Locale.US);
        if (t.contains("INT")) return 'i';
        if (t.contains("CHAR") || t.contains("CLOB") || t.contains("TEXT")) return 't';
        if (t.contains("REAL") || t.contains("FLOA") || t.contains("DOUB")) return 'r';
        return '?';
    }

    // ---------- export ----------

    static String toJson(DbHelper helper) throws JSONException {
        SQLiteDatabase db = helper.getReadableDatabase();
        JSONObject root = new JSONObject();
        root.put("app", APP_ID);
        root.put("format", FORMAT);
        root.put("db_version", db.getVersion());
        root.put(
                "exported_at",
                new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));

        for (String table : listTables(db)) {
            JSONArray arr = new JSONArray();
            Cursor c = db.query("\"" + table + "\"", null, null, null, null, null, "rowid");
            try {
                int n = c.getColumnCount();
                while (c.moveToNext()) {
                    JSONObject o = new JSONObject();
                    for (int i = 0; i < n; i++) {
                        String name = c.getColumnName(i);
                        switch (c.getType(i)) {
                            case Cursor.FIELD_TYPE_NULL:
                                o.put(name, JSONObject.NULL);
                                break;
                            case Cursor.FIELD_TYPE_INTEGER:
                                o.put(name, c.getLong(i));
                                break;
                            case Cursor.FIELD_TYPE_FLOAT:
                                o.put(name, c.getDouble(i));
                                break;
                            case Cursor.FIELD_TYPE_BLOB:
                                break; // Cashle stores no blobs
                            default:
                                o.put(name, c.getString(i));
                        }
                    }
                    arr.put(o);
                }
            } finally {
                c.close();
            }
            root.put(table, arr);
        }
        return root.toString(2);
    }

    private static boolean isSameData(String currentJson, String existingJson) {
        try {
            if (existingJson.startsWith("\uFEFF")) existingJson = existingJson.substring(1);
            JSONObject a = new JSONObject(currentJson);
            JSONObject b = new JSONObject(existingJson.trim());
            a.remove("exported_at");
            b.remove("exported_at");
            return a.toString().equals(b.toString());
        } catch (JSONException e) {
            return false;
        }
    }

    /** The folder the user chose for backups, or null if none is set or access was lost. */
    public static Uri getFolder(Context ctx) {
        String s =
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FOLDER, null);
        if (s == null) return null;
        Uri uri = Uri.parse(s);
        for (UriPermission p : ctx.getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(uri) && p.isWritePermission()) return uri;
        }
        return null;
    }

    /** Remembers the folder (a tree uri from ACTION_OPEN_DOCUMENT_TREE) across restarts. */
    public static void setFolder(Context ctx, Uri tree) throws BackupException {
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try {
            ctx.getContentResolver().takePersistableUriPermission(tree, flags);
        } catch (SecurityException e) {
            throw new BackupException(R.string.backup_err_io);
        }
        String old =
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FOLDER, null);
        if (old != null && !old.equals(tree.toString())) {
            try { // Android limits how many folders an app may keep access to
                ctx.getContentResolver().releasePersistableUriPermission(Uri.parse(old), flags);
            } catch (SecurityException ignored) {
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FOLDER, tree.toString())
                .apply();
    }

    /** Display name of the chosen folder (best effort). */
    public static String getFolderName(Context ctx, Uri tree) {
        try {
            Uri doc =
                    DocumentsContract.buildDocumentUriUsingTree(
                            tree, DocumentsContract.getTreeDocumentId(tree));
            try (Cursor c =
                    ctx.getContentResolver()
                            .query(
                                    doc,
                                    new String[] {DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                                    null,
                                    null,
                                    null)) {
                if (c != null && c.moveToFirst()) return c.getString(0);
            }
        } catch (RuntimeException ignored) {
        }
        String seg = tree.getLastPathSegment();
        return seg == null ? "?" : seg;
    }

    /**
     * Writes the backup into the chosen folder, replacing the previous backup file.
     *
     * @return true if the backup was written, false if the existing backup file is already up to
     *     date.
     */
    public static boolean saveToFolder(Context ctx, DbHelper helper, Uri tree)
            throws BackupException {
        try {
            String json = toJson(helper);
            ContentResolver cr = ctx.getContentResolver();
            String treeId = DocumentsContract.getTreeDocumentId(tree);
            Uri file = findChild(cr, tree, treeId, FILE_NAME);
            if (file != null) {
                try (InputStream is = cr.openInputStream(file)) {
                    if (is != null) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
                        String existing = new String(out.toByteArray(), StandardCharsets.UTF_8);
                        if (isSameData(json, existing)) {
                            return false;
                        }
                    }
                } catch (IOException ignored) {
                    // If reading fails, proceed to overwrite with a fresh backup
                }
            } else {
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId);
                file = DocumentsContract.createDocument(cr, parent, "application/json", FILE_NAME);
            }
            if (file == null) throw new IOException("cannot create file");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = cr.openOutputStream(file, "wt")) { // "wt" = overwrite
                if (os == null) throw new IOException("no stream");
                os.write(bytes);
                os.flush();
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_BACKUP, System.currentTimeMillis())
                    .apply();
            return true;
        } catch (JSONException | IOException | RuntimeException e) {
            throw new BackupException(R.string.backup_err_io);
        }
    }

    private static Uri findChild(ContentResolver cr, Uri tree, String parentId, String name) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        try (Cursor c =
                cr.query(
                        children,
                        new String[] {
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME
                        },
                        null,
                        null,
                        null)) {
            while (c != null && c.moveToNext()) {
                if (name.equals(c.getString(1))) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
                }
            }
        }
        return null;
    }

    /** Time of the last successful backup on this device, or 0 if there was none. */
    public static long getLastBackup(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_BACKUP, 0);
    }

    // ---------- import ----------

    /** Reads and validates a backup file. Does NOT change the database. */
    public static Backup readFrom(Context ctx, DbHelper helper, Uri uri) throws BackupException {
        String text;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IOException("no stream");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > MAX_BYTES) throw new BackupException(R.string.backup_err_invalid);
                out.write(buf, 0, n);
            }
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException | SecurityException e) {
            throw new BackupException(R.string.backup_err_io);
        }
        return parse(text, helper.getReadableDatabase());
    }

    static Backup parse(String text, SQLiteDatabase db) throws BackupException {
        if (text.startsWith("\uFEFF")) text = text.substring(1); // strip BOM

        JSONObject root;
        try {
            root = new JSONObject(text.trim());
        } catch (JSONException e) {
            throw new BackupException(R.string.backup_err_invalid);
        }

        int format = root.optInt("format", 0);
        if (!APP_ID.equals(root.optString("app")) || format < 1) {
            throw new BackupException(R.string.backup_err_not_cashle);
        }
        // A file from a newer app could hold columns this version does not know: refuse it
        // instead of silently dropping data.
        if (format > FORMAT || root.optInt("db_version", 0) > db.getVersion()) {
            throw new BackupException(R.string.backup_err_newer);
        }
        migrate(root, format);

        Backup b = new Backup();
        b.exportedAt = root.optString("exported_at", "");

        for (String table : listTables(db)) {
            JSONArray arr = root.optJSONArray(table);
            if (arr == null) {
                // Older backups may lack newer tables (they restore as empty), never core ones
                if (contains(CORE_TABLES, table)) {
                    throw new BackupException(R.string.backup_err_invalid);
                }
                b.rows.put(table, new ArrayList<ContentValues>());
                continue;
            }
            b.rows.put(table, parseRows(arr, columns(db, table)));
        }
        checkLinks(b);
        return b;
    }

    // Hook for future layout changes: convert files older than FORMAT in place here
    // (for example multiply amounts when the minor-unit scale changes).
    private static void migrate(JSONObject root, int fromFormat) {}

    private static List<ContentValues> parseRows(JSONArray arr, List<Col> cols)
            throws BackupException {
        List<ContentValues> list = new ArrayList<>();
        try {
            for (int r = 0; r < arr.length(); r++) {
                JSONObject o = arr.optJSONObject(r);
                if (o == null) throw new BackupException(R.string.backup_err_invalid);
                ContentValues cv = new ContentValues();
                for (Col col : cols) {
                    boolean present = o.has(col.name) && !o.isNull(col.name);
                    if (present) {
                        put(cv, col, o);
                        continue;
                    }
                    if (col.pk) throw new BackupException(R.string.backup_err_invalid);
                    // Explicit null: keep it if allowed. Missing (or null in a NOT NULL column):
                    // leave the column out so its DEFAULT applies.
                    if (o.has(col.name) && !col.notNull) cv.putNull(col.name);
                }
                list.add(cv);
            }
        } catch (JSONException e) {
            throw new BackupException(R.string.backup_err_invalid);
        }
        return list;
    }

    // Converts by the live column type, because JSON writes 1.0 as 1
    private static void put(ContentValues cv, Col col, JSONObject o) throws JSONException {
        switch (col.kind) {
            case 'i':
                cv.put(col.name, o.getLong(col.name));
                break;
            case 'r':
                cv.put(col.name, o.getDouble(col.name));
                break;
            case 't':
                cv.put(col.name, o.getString(col.name));
                break;
            default:
                Object v = o.get(col.name);
                if (v instanceof Integer || v instanceof Long) {
                    cv.put(col.name, ((Number) v).longValue());
                } else if (v instanceof Number) {
                    cv.put(col.name, ((Number) v).doubleValue());
                } else if (v instanceof Boolean) {
                    cv.put(col.name, ((Boolean) v) ? 1 : 0);
                } else {
                    cv.put(col.name, String.valueOf(v));
                }
        }
    }

    private static List<ContentValues> rowsOf(Backup b, String table) {
        List<ContentValues> list = b.rows.get(table);
        return list == null ? Collections.<ContentValues>emptyList() : list;
    }

    // Guards against damaged or hand-edited files: every link must resolve inside the file.
    // If the currency identity ever changes (for example category:code), update it here too.
    private static void checkLinks(Backup b) throws BackupException {
        Set<Long> accounts = new HashSet<>();
        for (ContentValues cv : rowsOf(b, "accounts")) accounts.add(cv.getAsLong("id"));
        Set<Long> debts = new HashSet<>();
        for (ContentValues cv : rowsOf(b, "debts")) debts.add(cv.getAsLong("id"));
        Set<String> currencies = new HashSet<>();
        for (ContentValues cv : rowsOf(b, "currencies")) currencies.add(cv.getAsString("code"));

        for (ContentValues cv : rowsOf(b, "transactions")) {
            Long acc = cv.getAsLong("account_id");
            Long to = cv.getAsLong("to_account_id");
            Long debt = cv.getAsLong("debt_id");
            String cur = cv.getAsString("currency");
            String toCur = cv.getAsString("to_currency");
            boolean ok =
                    acc != null
                            && accounts.contains(acc)
                            && (to == null || to == 0 || accounts.contains(to))
                            && (debt == null || debt == 0 || debts.contains(debt))
                            && cur != null
                            && currencies.contains(cur)
                            && (toCur == null || toCur.isEmpty() || currencies.contains(toCur));
            if (!ok) throw new BackupException(R.string.backup_err_inconsistent);
        }

        for (ContentValues cv : rowsOf(b, "debts")) {
            String cur = cv.getAsString("currency");
            if (cur == null || !currencies.contains(cur)) {
                throw new BackupException(R.string.backup_err_inconsistent);
            }
        }
    }

    /** Replaces ALL data with the backup, in one transaction (all or nothing). */
    public static void restore(DbHelper helper, Backup b) throws BackupException {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (String table : listTables(db)) db.delete("\"" + table + "\"", null, null);
            try {
                // Forget old auto-increment counters; inserting explicit ids sets them again
                db.execSQL("DELETE FROM sqlite_sequence");
            } catch (SQLException ignored) {
                // no auto-increment tables: nothing to reset
            }
            for (Map.Entry<String, List<ContentValues>> e : b.rows.entrySet()) {
                for (ContentValues cv : e.getValue()) {
                    db.insertOrThrow("\"" + e.getKey() + "\"", null, cv);
                }
            }
            db.setTransactionSuccessful();
        } catch (SQLException e) {
            throw new BackupException(R.string.backup_err_inconsistent);
        } finally {
            db.endTransaction();
        }
    }
}
