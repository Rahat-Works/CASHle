package com.rahat.cashle;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

/**
 * The Settings screen: every option sits directly on it, no second menu to open.
 * All the work is done by SettingsActions; this class only lays out the list.
 */
public class SettingsActivity extends AppCompatActivity {

    private SettingsActions actions;
    private TextView backupCaption;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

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
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        t.setBackgroundResource(tv.resourceId);
        t.setOnClickListener(click);
        parent.addView(t);
    }

    TextView addCaption(LinearLayout parent) {
        TextView t = new TextView(this);
        t.setTextSize(13);
        t.setAlpha(0.6f);
        t.setPadding(dp(32), 0, dp(32), dp(12));
        parent.addView(t);
        return t;
    }

    void refreshCaption() {
        if (backupCaption != null) backupCaption.setText(actions.caption());
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        // Must be created here: its result launchers have to exist before the screen starts
        actions = new SettingsActions(this, this::refreshCaption);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Top bar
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
        title.setText(R.string.menu_settings);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        top.addView(title);
        root.addView(top);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        addHeader(list, R.string.menu_data);
        addItem(list, R.string.backup_export, v -> actions.startBackup());
        addItem(list, R.string.backup_restore, v -> actions.startRestore());
        addItem(list, R.string.backup_folder_change, v -> actions.pickFolder());
        backupCaption = addCaption(list);

        // Language and Theme (both "coming soon") are left out until they exist
        addDivider(list);
        addHeader(list, R.string.settings_preferences);
        addItem(
                list,
                R.string.numfmt_title,
                v -> startActivity(new Intent(this, NumberFormatActivity.class)));

        // Coffee and About (both "coming soon") are left out until they exist
        addDivider(list);
        addHeader(list, R.string.menu_community);
        addItem(list, R.string.menu_share, v -> actions.shareApp());
        addItem(list, R.string.menu_rate, v -> actions.rateApp());
        addItem(list, R.string.menu_bug, v -> actions.reportBug());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(
                scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refreshCaption();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCaption();
    }
}
