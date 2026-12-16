package com.rahat.cashle;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Everything the settings menu does: backup and restore, number format, share, rate, bug report.
 * Lives in its own class so the main screen's drawer can show these items directly.
 *
 * <p>Create it in onCreate of the host activity: the result launchers must exist before the screen
 * starts. onChanged is called after something changed, so the screen can refresh itself.
 */
public final class SettingsActions {

    static final String BUG_EMAIL = "rahatworks.dev@gmail.com";

    private final AppCompatActivity activity;
    private final Runnable onChanged;
    private final ActivityResultLauncher<Intent> folderLauncher;
    private final ActivityResultLauncher<Intent> importLauncher;

    public SettingsActions(AppCompatActivity activity, Runnable onChanged) {
        this.activity = activity;
        this.onChanged = onChanged;
        folderLauncher =
                activity.registerForActivityResult(
                        new ActivityResultContracts.StartActivityForResult(),
                        result -> {
                            Uri uri = pickedUri(result);
                            if (uri != null) doChooseFolder(uri);
                        });
        importLauncher =
                activity.registerForActivityResult(
                        new ActivityResultContracts.StartActivityForResult(),
                        result -> {
                            Uri uri = pickedUri(result);
                            if (uri != null) doReadBackup(uri);
                        });
    }

    // ---------- small helpers ----------

    private void toast(int res, int length) {
        Toast.makeText(activity, res, length).show();
    }

    private Uri pickedUri(ActivityResult result) {
        Intent data = result.getData();
        return (result.getResultCode() == Activity.RESULT_OK && data != null)
                ? data.getData()
                : null;
    }

    private void launch(ActivityResultLauncher<Intent> launcher, Intent intent) {
        try {
            launcher.launch(intent);
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_app_found, Toast.LENGTH_SHORT);
        }
    }

    // ---------- backup and restore ----------

    /** Backs up into the saved folder; asks for the folder first if there is none yet. */
    public void startBackup() {
        Uri folder = BackupManager.getFolder(activity);
        if (folder == null) pickFolder();
        else doBackup(folder);
    }

    /** Pick (or create) a folder once; every backup then overwrites the same file in it. */
    public void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        launch(folderLauncher, i);
    }

    public void startRestore() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*"); // some file apps label .json files as text or octet-stream
        Uri folder = BackupManager.getFolder(activity);
        if (folder != null && Build.VERSION.SDK_INT >= 26) {
            try { // start the picker inside the backup folder
                i.putExtra(
                        DocumentsContract.EXTRA_INITIAL_URI,
                        DocumentsContract.buildDocumentUriUsingTree(
                                folder, DocumentsContract.getTreeDocumentId(folder)));
            } catch (RuntimeException ignored) {
            }
        }
        launch(importLauncher, i);
    }

    private void doChooseFolder(Uri tree) {
        try {
            BackupManager.setFolder(activity, tree);
        } catch (BackupManager.BackupException e) {
            toast(e.messageRes, Toast.LENGTH_LONG);
            return;
        }
        doBackup(tree); // back up right away so the file is there
    }

    private void doBackup(Uri folder) {
        try {
            boolean saved = BackupManager.saveToFolder(activity, new DbHelper(activity), folder);
            toast(saved ? R.string.backup_done : R.string.backup_up_to_date, Toast.LENGTH_SHORT);
        } catch (BackupManager.BackupException e) {
            toast(e.messageRes, Toast.LENGTH_LONG);
        }
        onChanged.run();
    }

    // Step 1: read and validate the file (database untouched), then ask for confirmation
    private void doReadBackup(Uri uri) {
        try {
            BackupManager.Backup backup =
                    BackupManager.readFrom(activity, new DbHelper(activity), uri);
            confirmRestore(backup);
        } catch (BackupManager.BackupException e) {
            toast(e.messageRes, Toast.LENGTH_LONG);
        }
    }

    private void confirmRestore(BackupManager.Backup backup) {
        String when = backup.exportedAt.isEmpty() ? "?" : backup.exportedAt;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.backup_restore_title)
                .setMessage(
                        activity.getString(
                                R.string.backup_restore_confirm,
                                when,
                                backup.count("accounts"),
                                backup.count("transactions"),
                                backup.count("debts"),
                                backup.count("currencies")))
                .setPositiveButton(R.string.backup_restore_action, (d, w) -> doRestore(backup))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // Step 2: replace everything, then reopen the app from the start so every screen reloads
    private void doRestore(BackupManager.Backup backup) {
        try {
            BackupManager.restore(new DbHelper(activity), backup);
        } catch (BackupManager.BackupException e) {
            toast(e.messageRes, Toast.LENGTH_LONG);
            return;
        }
        toast(R.string.backup_restored, Toast.LENGTH_SHORT);
        Intent i = new Intent(activity, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(i);
        activity.finish();
    }

    /** Two lines for the menu: last backup time and the backup folder. */
    public String caption() {
        long t = BackupManager.getLastBackup(activity);
        String last;
        if (t == 0) {
            last = activity.getString(R.string.backup_last_never);
        } else {
            String when =
                    DateFormat.getDateTimeInstance(
                                    DateFormat.MEDIUM, DateFormat.SHORT, Locale.ENGLISH)
                            .format(new Date(t));
            last = activity.getString(R.string.backup_last, when);
        }
        Uri folder = BackupManager.getFolder(activity);
        String where =
                folder == null
                        ? activity.getString(R.string.backup_folder_none)
                        : activity.getString(
                                R.string.backup_folder,
                                BackupManager.getFolderName(activity, folder));
        return last + "\n" + where;
    }

    // ---------- number format ----------

    public void chooseNumberFormat() {
        DbHelper db = new DbHelper(activity);
        String[] labels = {
            activity.getString(R.string.numfmt_off),
            activity.getString(R.string.numfmt_k),
            activity.getString(R.string.numfmt_m),
            activity.getString(R.string.numfmt_b)
        };
        String[] values = {"0", "3", "6", "9"};
        String current = db.getSetting(Fmt.KEY_COMPACT_FROM, "0");
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(current)) checked = i;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.numfmt_title)
                .setSingleChoiceItems(
                        labels,
                        checked,
                        (d, which) -> {
                            db.setSetting(Fmt.KEY_COMPACT_FROM, values[which]);
                            d.dismiss();
                            onChanged.run();
                        })
                .show();
    }

    // ---------- community ----------

    private String playUrl() {
        return "https://play.google.com/store/apps/details?id=" + activity.getPackageName();
    }

    public void shareApp() {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, activity.getString(R.string.share_text, playUrl()));
        activity.startActivity(Intent.createChooser(i, activity.getString(R.string.share_title)));
    }

    public void rateApp() {
        try {
            activity.startActivity(
                    new Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("market://details?id=" + activity.getPackageName())));
        } catch (ActivityNotFoundException e) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(playUrl())));
            } catch (ActivityNotFoundException e2) {
                toast(R.string.no_app_found, Toast.LENGTH_SHORT);
            }
        }
    }

    public void reportBug() {
        String version = "?";
        try {
            version =
                    activity.getPackageManager()
                            .getPackageInfo(activity.getPackageName(), 0)
                            .versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        String device = Build.MANUFACTURER + " " + Build.MODEL;

        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"));
        i.putExtra(Intent.EXTRA_EMAIL, new String[] {BUG_EMAIL});
        i.putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.bug_subject));
        i.putExtra(
                Intent.EXTRA_TEXT,
                activity.getString(R.string.bug_body, version, Build.VERSION.RELEASE, device));
        try {
            activity.startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_app_found, Toast.LENGTH_SHORT);
        }
    }
}
