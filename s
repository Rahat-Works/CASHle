[1mdiff --git a/.cg/gradle-sync/project.pb b/.cg/gradle-sync/project.pb[m
[1mindex 58786ab..f55db7a 100644[m
Binary files a/.cg/gradle-sync/project.pb and b/.cg/gradle-sync/project.pb differ
[1mdiff --git a/.cg/gradle-sync/sync.pb b/.cg/gradle-sync/sync.pb[m
[1mindex 5cadffe..65eb7ee 100644[m
[1m--- a/.cg/gradle-sync/sync.pb[m
[1m+++ b/.cg/gradle-sync/sync.pb[m
[36m@@ -1,9 +1,9 @@[m
 [m
[31m-2./storage/emulated/0/CodeOnTheGoProjects/Cashle1795765184360"ß[m
[32m+[m[32m2./storage/emulated/0/CodeOnTheGoProjects/Cashle1795797036033"ß[m
 app/build.gradle.ktsC/storage/emulated/0/CodeOnTheGoProjects/Cashle/app/build.gradle.ktsﬁ( è…÷·†4*@e450e52762fd96751871ea67e9c42d582f101b43450bb742974d8b33bda95bb8"ü[m
 build.gradle.kts?/storage/emulated/0/CodeOnTheGoProjects/Cashle/build.gradle.kts¢ ªÀ÷·†4*@894c92aa66d7ae56d21573617b028f15675252935e41e9fd8165c4b41cec3d37"°[m
 gradle.properties@/storage/emulated/0/CodeOnTheGoProjects/Cashle/gradle.propertiesŒ[m
  «À÷·†4*@194f9064020d41d27decd9e74375ff1459b75854f0d68f38e0375ca3b4f031b4"œ[m
 (gradle/wrapper/gradle-wrapper.propertiesW/storage/emulated/0/CodeOnTheGoProjects/Cashle/gradle/wrapper/gradle-wrapper.propertiesﬁ ÁÀ÷·†4*@80dbd23007872ba453e1dcc698121d3c18d71e937a413f7543761a6d4ce93e40"•[m
 settings.gradle.ktsB/storage/emulated/0/CodeOnTheGoProjects/Cashle/settings.gradle.kts© ˚À÷·†4*@b1849dc73c72c2d8f2710fd8bb1f750420d17ab41b679e91d8665d83bb906a51*ç[m
[31m-I/storage/emulated/0/CodeOnTheGoProjects/Cashle/.cg/gradle-sync/project.pb@12339218a1d28d604d6f1d81f17020f822acd1643f6da87d26075c3209ed9053[m
\ No newline at end of file[m
[32m+[m[32mI/storage/emulated/0/CodeOnTheGoProjects/Cashle/.cg/gradle-sync/project.pb@af4ee8a9ad94c0cdf3b8949eae3982983f1ce976102e3c03fbc06a595c398149[m
\ No newline at end of file[m
[1mdiff --git a/app/src/main/AndroidManifest.xml b/app/src/main/AndroidManifest.xml[m
[1mindex 9c56196..737799b 100644[m
[1m--- a/app/src/main/AndroidManifest.xml[m
[1m+++ b/app/src/main/AndroidManifest.xml[m
[36m@@ -3,7 +3,8 @@[m
 <manifest[m
     xmlns:android="http://schemas.android.com/apk/res/android"[m
     xmlns:tools="http://schemas.android.com/tools">[m
[31m-   ‚Äã<uses-permission android:name="android.permission.INTERNET" />[m
[32m+[m[32m    ‚Äã[m
[32m+[m[32m    <uses-permission android:name="android.permission.INTERNET" />[m
     <application[m
         android:allowBackup="true"[m
         android:icon="@mipmap/ic_launcher"[m
[36m@@ -31,6 +32,10 @@[m
         <activity[m
             android:name=".CurrenciesActivity"[m
             android:exported="false" />[m
[32m+[m[32m        <activity[m
[32m+[m[32m            android:name=".LimitsActivity"[m
[32m+[m[32m            android:exported="false"[m
[32m+[m[32m            android:windowSoftInputMode="adjustResize" />[m
 [m
     </application>[m
 </manifest>[m
[1mdiff --git a/app/src/main/java/com/rahat/cashle/CurrenciesActivity.java b/app/src/main/java/com/rahat/cashle/CurrenciesActivity.java[m
[1mindex 99cd63f..4787813 100644[m
[1m--- a/app/src/main/java/com/rahat/cashle/CurrenciesActivity.java[m
[1m+++ b/app/src/main/java/com/rahat/cashle/CurrenciesActivity.java[m
[36m@@ -174,14 +174,17 @@[m [mpublic class CurrenciesActivity extends AppCompatActivity {[m
                 field([m
                         getString(R.string.rate_hint, mainCode),[m
                         InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);[m
[31m-        rate.setText(fmt(c.rateToTry));[m
[32m+[m[32m        final String original = fmt(c.rateToTry);[m
[32m+[m[32m        rate.setText(original);[m
         new AlertDialog.Builder(this)[m
                 .setTitle(c.code)[m
                 .setView(box(rate))[m
                 .setPositiveButton([m
                         R.string.save,[m
                         (d, w) -> {[m
[31m-                            double r = parseRate(rate.getText().toString());[m
[32m+[m[32m                            String text = rate.getText().toString().trim();[m
[32m+[m[32m                            if (text.equals(original)) return; // untouched: keep exact rate[m
[32m+[m[32m                            double r = parseRate(text);[m
                             if (r <= 0) {[m
                                 toast(R.string.err_currency);[m
                                 return;[m
[1mdiff --git a/app/src/main/java/com/rahat/cashle/DbHelper.java b/app/src/main/java/com/rahat/cashle/DbHelper.java[m
[1mindex 5df084c..bb5730f 100644[m
[1m--- a/app/src/main/java/com/rahat/cashle/DbHelper.java[m
[1m+++ b/app/src/main/java/com/rahat/cashle/DbHelper.java[m
[36m@@ -455,20 +455,39 @@[m [mpublic class DbHelper extends SQLiteOpenHelper {[m
 [m
     // Makes `code` the main currency. All rates and limits are rebased so values stay the same.[m
     public void setMainCurrency(String code) {[m
[31m-        if (code.equals(getMainCurrency())) return;[m
[32m+[m[32m        String oldMain = getMainCurrency();[m
[32m+[m[32m        if (code.equals(oldMain)) return;[m
 [m
         double newRate = 0;[m
         List<Currency> all = getAllCurrencies();[m
         for (Currency c : all) if (c.code.equals(code)) newRate = c.rateToTry;[m
         if (newRate <= 0) return;[m
 [m
[32m+[m[32m        Map<String, Double> rebased = new HashMap<>();[m
[32m+[m[32m        for (Currency c : all) {[m
[32m+[m[32m            rebased.put(c.code, c.code.equals(code) ? 1.0 : c.rateToTry / newRate);[m
[32m+[m[32m        }[m
[32m+[m
         SQLiteDatabase w = getWritableDatabase();[m
         w.beginTransaction();[m
         try {[m
[31m-            for (Currency c : all) setRate(c.code, c.rateToTry / newRate);[m
[32m+[m[32m            for (Map.Entry<String, Double> e : rebased.entrySet())[m
[32m+[m[32m                setRate(e.getKey(), e.getValue());[m
[32m+[m
             for (String key : new String[] {"daily_limit", "weekly_limit", "monthly_limit"}) {[m
[31m-                long old = Long.parseLong(getSetting(key, "0"));[m
[31m-                setSetting(key, String.valueOf(Math.round(old / newRate)));[m
[32m+[m[32m                String amt = getSetting(key + "_amt", "");[m
[32m+[m[32m                String cur = getSetting(key + "_cur", oldMain);[m
[32m+[m[32m                if (amt.isEmpty()) { // legacy/seeded limit: treat as typed in the old main[m
[32m+[m[32m                    long old = Long.parseLong(getSetting(key, "0"));[m
[32m+[m[32m                    if (old <= 0) continue;[m
[32m+[m[32m                    amt = String.valueOf(old / 100.0);[m
[32m+[m[32m                    cur = oldMain;[m
[32m+[m[32m                }[m
[32m+[m[32m                Double r = rebased.get(cur);[m
[32m+[m[32m                long minor = Math.round(Double.parseDouble(amt) * (r == null ? 1.0 : r) * 100);[m
[32m+[m[32m                setSetting(key, String.valueOf(minor));[m
[32m+[m[32m                setSetting(key + "_amt", amt);[m
[32m+[m[32m                setSetting(key + "_cur", cur);[m
             }[m
             setSetting("main_currency", code);[m
             w.setTransactionSuccessful();[m
[1mdiff --git a/app/src/main/java/com/rahat/cashle/MainActivity.java b/app/src/main/java/com/rahat/cashle/MainActivity.java[m
[1mindex 4d34c1a..be7ca05 100644[m
[1m--- a/app/src/main/java/com/rahat/cashle/MainActivity.java[m
[1m+++ b/app/src/main/java/com/rahat/cashle/MainActivity.java[m
[36m@@ -39,6 +39,12 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
         return (int) (v * getResources().getDisplayMetrics().density);[m
     }[m
 [m
[32m+[m[32m    double rateOf(String code) {[m
[32m+[m[32m        if (code.equals(mainCode)) return 1.0;[m
[32m+[m[32m        DbHelper.Currency c = currencyMap.get(code);[m
[32m+[m[32m        return (c == null || c.rateToTry <= 0) ? 1.0 : c.rateToTry;[m
[32m+[m[32m    }[m
[32m+[m
     void soon() {[m
         Toast.makeText(this, R.string.coming_soon, Toast.LENGTH_SHORT).show();[m
     }[m
[36m@@ -151,7 +157,7 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
         // Menu panel takes 80% of the screen width[m
         View panel = findViewById(R.id.menu_panel);[m
         ViewGroup.LayoutParams lp = panel.getLayoutParams();[m
[31m-        lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.8f);[m
[32m+[m[32m        lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.6f);[m
         panel.setLayoutParams(lp);[m
 [m
         // Menu[m
[36m@@ -173,7 +179,7 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
                 menuList,[m
                 R.string.menu_currencies,[m
                 v -> startActivity(new Intent(this, CurrenciesActivity.class)));[m
[31m-        addItem(menuList, R.string.menu_limits, v -> soon());[m
[32m+[m[32m        addItem(menuList, R.string.menu_limits, v -> startActivity(new Intent(this, LimitsActivity.class)));[m
 [m
         addDivider(menuList);[m
         addHeader(menuList, R.string.menu_data);[m
[36m@@ -228,6 +234,7 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
         accountMap.clear();[m
         for (DbHelper.Account a : db.getAccounts(true)) accountMap.put(a.id, a);[m
 [m
[32m+[m[32m        mainCode = db.getMainCurrency();[m
         displayCode = db.getSetting("display_currency", mainCode);[m
         boolean active = false;[m
         for (DbHelper.Currency c : currencies) if (c.code.equals(displayCode)) active = true;[m
[36m@@ -247,6 +254,7 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
         displayCode = currencies.get((index + 1) % currencies.size()).code;[m
         db.setSetting("display_currency", displayCode);[m
         showTotal();[m
[32m+[m[32m        showBars();[m
     }[m
 [m
     void showBars() {[m
[36m@@ -268,16 +276,34 @@[m [mpublic class MainActivity extends AppCompatActivity {[m
         addBar(R.string.monthly, db.getSpentMain(monthStart, today), "monthly_limit");[m
     }[m
 [m
[31m-    void addBar(int label, double spentTry, String limitKey) {[m
[31m-        long limit = Long.parseLong(db.getSetting(limitKey, "0"));[m
[31m-        long spent = Math.round(spentTry * 100);[m
[31m-        int percent = limit > 0 ? (int) Math.min(100, spent * 100 / limit) : 0;[m
[32m+[m[32m    void addBar(int label, double spentMain, String limitKey) {[m
[32m+[m[32m        long limitMain = Long.parseLong(db.getSetting(limitKey, "0"));[m
[32m+[m[32m        String amt = db.getSetting(limitKey + "_amt", "");[m
[32m+[m[32m        String cur = db.getSetting(limitKey + "_cur", mainCode);[m
[32m+[m[32m        double rate = rateOf(displayCode);[m
[32m+[m
[32m+[m[32m        double limitShown;[m
[32m+[m[32m        if (limitMain <= 0) limitShown = 0;[m
[32m+[m[32m        else if (amt.isEmpty()) limitShown = limitMain / 100.0 / rate; // legacy value[m
[32m+[m[32m        else if (cur.equals(displayCode)) limitShown = Double.parseDouble(amt);[m
[32m+[m[32m        else limitShown = Double.parseDouble(amt) * rateOf(cur) / rate;[m
[32m+[m
[32m+[m[32m        double spentShown = spentMain / rate;[m
[32m+[m[32m        int percent = limitShown > 0 ? (int) Math.min(100, spentShown * 100 / limitShown) : 0;[m
 [m
         View row = getLayoutInflater().inflate(R.layout.row_limit, bars, false);[m
         ((TextView) row.findViewById(R.id.limit_label)).setText(label);[m
         ((ProgressBar) row.findViewById(R.id.limit_bar)).setProgress(percent);[m
[31m-        ((TextView) row.findViewById(R.id.limit_value))[m
[31m-                .setText(money(spent) + " / " + money(limit) + " " + symbol(mainCode));[m
[32m+[m[32m        String sym = symbol(displayCode);[m
[32m+[m[32m        String valueText =[m
[32m+[m[32m                limitShown > 0[m
[32m+[m[32m                        ? money(Math.round(spentShown * 100))[m
[32m+[m[32m                                + " / "[m
[32m+[m[32m                                + money(Math.round(limitShown * 100))[m
[32m+[m[32m                                + " "[m
[32m+[m[32m                                + sym[m
[32m+[m[32m                        : money(Math.round(spentShown * 100)) + " " + sym;[m
[32m+[m[32m        ((TextView) row.findViewById(R.id.limit_value)).setText(valueText);[m
         bars.addView(row);[m
     }[m
 [m
[1mdiff --git a/app/src/main/res/values/strings.xml b/app/src/main/res/values/strings.xml[m
[1mindex b5301b5..33c7218 100644[m
[1m--- a/app/src/main/res/values/strings.xml[m
[1m+++ b/app/src/main/res/values/strings.xml[m
[36m@@ -11,7 +11,9 @@[m
     <string name="bug_body">Describe the problem here:\n\n\nIf it helps, attach a screenshot of the problem. Please hide or crop any balances or personal financial information first.\n\n---\nApp version: %1$s\nAndroid: %2$s\nDevice: %3$s</string>[m
     <string name="no_app_found">No app found</string>[m
     <string name="app_name">Cashle</string>[m
[31m-    <string name="logo" translatable="false">‚Ç¨ASHle</string>[m
[32m+[m[32m    <string[m
[32m+[m[32m            name="logo"[m
[32m+[m[32m            translatable="false">‚Ç¨ASHle</string>[m
     <string name="open_calendar">Calendar</string>[m
     <string name="open_menu">Menu</string>[m
     <string name="daily">Daily</string>[m
[36m@@ -36,10 +38,10 @@[m
     <string name="back">Back</string>[m
     <string name="label_type">Transaction type</string>[m
     <string-array name="transaction_types">[m
[31m-    <item>Spend</item>[m
[31m-    <item>Receive</item>[m
[31m-    <item>Exchange</item>[m
[31m-    <item>Transfer</item>[m
[32m+[m[32m        <item>Spend</item>[m
[32m+[m[32m        <item>Receive</item>[m
[32m+[m[32m        <item>Exchange</item>[m
[32m+[m[32m        <item>Transfer</item>[m
     </string-array>[m
     <string name="label_from">From</string>[m
     <string name="label_to">To</string>[m
[36m@@ -77,4 +79,7 @@[m
     <string name="err_exists">Already exists</string>[m
     <string name="err_currency">Enter a code, symbol and rate</string>[m
     <string name="set_as_main">Set as main</string>[m
[31m-</resources>[m
\ No newline at end of file[m
[32m+[m[32m    <string name="title_limits">Limits</string>[m
[32m+[m[32m    <string name="limit_hint">No limit</string>[m
[32m+[m[32m    <string name="limits_saved">Limits saved</string>[m
[32m+[m[32m</resources>[m
