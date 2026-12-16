package com.rahat.cashle;

import android.content.Context;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * The one place that turns amounts into text, so every screen shows numbers the same way.
 *
 * <ul>
 *   <li>Normal amounts keep 2 decimals ("250", "250,50").
 *   <li>Small values get 4 significant figures, so 0.0000168 BTC no longer shows as "0".
 *   <li>Every place that shows money is a {@link Surface} with its own optional shortening
 *       threshold (K / M / B). A "~" marks a shortened number that dropped digits ("~10.5B").
 * </ul>
 *
 * Display only: input fields use plain() or typed(), and nothing here changes stored data.
 */
public final class Fmt {

    /** Every place in the app that shows money; each one can be shortened on its own. */
    public enum Surface {
        NET_WORTH,
        BARS,
        TRANSACTIONS,
        CALENDAR,
        BALANCES,
        RATES,
        DEBTS
    }

    /** Setting: fallback threshold for every surface that has none of its own. */
    public static final String KEY_COMPACT_FROM = "num_compact_from";

    /** Setting: decimals kept when shortened (default 1, so 10.5B). */
    public static final String KEY_COMPACT_DECIMALS = "num_compact_decimals";

    /** Setting: "1" (default) marks shortened numbers that dropped digits with ~, "0" hides it. */
    public static final String KEY_TILDE = "num_tilde";

    /** Setting key holding one surface's threshold: "0" = full numbers, else 3, 6 or 9. */
    public static String key(Surface s) {
        return "num_from_" + s.name().toLowerCase(Locale.ROOT);
    }

    private static final int SIG_DIGITS = 4;
    private static final int MIN_DECIMALS = 2;
    private static final int MAX_DECIMALS = 12;
    private static final int[] EXPS = {12, 9, 6, 3}; // descending, same order as suffix[]

    private final int fallbackFrom;
    private final int[] from = new int[Surface.values().length];
    private final int compactDecimals;
    private final boolean tilde;
    private final String[] suffix = new String[4]; // T, B, M, K

    public Fmt(Context ctx, DbHelper db) {
        fallbackFrom = clamp(parseInt(db.getSetting(KEY_COMPACT_FROM, "0"), 0), 0, 12);
        for (Surface s : Surface.values()) {
            String saved = db.getSetting(key(s), String.valueOf(fallbackFrom));
            from[s.ordinal()] = clamp(parseInt(saved, fallbackFrom), 0, 12);
        }
        compactDecimals = clamp(parseInt(db.getSetting(KEY_COMPACT_DECIMALS, "1"), 1), 0, 3);
        tilde = !"0".equals(db.getSetting(KEY_TILDE, "1"));
        suffix[0] = ctx.getString(R.string.num_suffix_t);
        suffix[1] = ctx.getString(R.string.num_suffix_b);
        suffix[2] = ctx.getString(R.string.num_suffix_m);
        suffix[3] = ctx.getString(R.string.num_suffix_k);
    }

    // ---------- settings as seen by the settings screen ----------

    /** Threshold of one surface: 0 = full numbers, else 3, 6, 9 (or 12). */
    public int from(Surface s) {
        return from[s.ordinal()];
    }

    public int decimals() {
        return compactDecimals;
    }

    public boolean tilde() {
        return tilde;
    }

    // ---------- display ----------

    /** An amount stored as minor units (cents), shown on the given surface. */
    public String amount(long minor, Surface s) {
        return format(BigDecimal.valueOf(minor, 2), from(s), Locale.getDefault());
    }

    /** A converted amount in major units (totals, spending, limits) on the given surface. */
    public String amount(double major, Surface s) {
        if (Double.isNaN(major) || Double.isInfinite(major)) return "–";
        return format(BigDecimal.valueOf(major), from(s), Locale.getDefault());
    }

    /** Same, using the fallback threshold. Screens should pass a surface instead. */
    public String amount(long minor) {
        return format(BigDecimal.valueOf(minor, 2), fallbackFrom, Locale.getDefault());
    }

    public String amount(double major) {
        if (Double.isNaN(major) || Double.isInfinite(major)) return "–";
        return format(BigDecimal.valueOf(major), fallbackFrom, Locale.getDefault());
    }

    /** For previews: show a value as if a threshold were chosen (0 = full numbers). */
    public String amountFrom(double major, int fromExp) {
        return format(BigDecimal.valueOf(major), fromExp, Locale.getDefault());
    }

    /** The full number, never shortened (for long-press to see the exact amount). */
    public String full(long minor) {
        return format(BigDecimal.valueOf(minor, 2), 0, Locale.getDefault());
    }

    public String full(double major) {
        if (Double.isNaN(major) || Double.isInfinite(major)) return "–";
        return format(BigDecimal.valueOf(major), 0, Locale.getDefault());
    }

    /** An exchange rate on the RATES surface. Uses a dot, like the rates list always did. */
    public String rateText(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "–";
        if (v == 0) return "0";
        return format(BigDecimal.valueOf(v), from(Surface.RATES), Locale.US);
    }

    /** An exchange rate, never shortened. */
    public static String rate(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "–";
        if (v == 0) return "0";
        return grouped(BigDecimal.valueOf(v), Locale.US);
    }

    // ---------- input fields ----------

    /** Text for an input field when showing a converted value: no grouping, 4 significant figures. */
    public static String plain(double major) {
        if (Double.isNaN(major) || Double.isInfinite(major) || major == 0) return "0";
        BigDecimal v = BigDecimal.valueOf(major);
        return v.setScale(decimalsFor(v), RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** What the user typed, cleaned up: up to 8 decimals, no grouping. */
    public static String typed(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "0";
        return BigDecimal.valueOf(v)
                .setScale(8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    // ---------- internals ----------

    private String format(BigDecimal v, int fromExp, Locale loc) {
        if (v.signum() == 0) return "0";
        if (fromExp > 0) {
            String c = compact(v, fromExp, loc);
            if (c != null) return c;
        }
        return grouped(v, loc);
    }

    // 10.5B style: pick the biggest suffix that fits, at or above the chosen threshold
    private String compact(BigDecimal v, int fromExp, Locale loc) {
        BigDecimal a = v.abs();
        for (int i = 0; i < EXPS.length; i++) {
            int exp = EXPS[i];
            if (exp < fromExp) break;
            if (a.compareTo(BigDecimal.TEN.pow(exp)) < 0) continue;

            BigDecimal scaled =
                    a.movePointLeft(exp).setScale(compactDecimals, RoundingMode.HALF_UP);
            boolean exact =
                    scaled.movePointRight(exp).compareTo(a.setScale(2, RoundingMode.HALF_UP)) == 0;
            BigDecimal shown = scaled.stripTrailingZeros();
            String num = groupedFixed(shown, Math.max(shown.scale(), 0), loc);
            return (v.signum() < 0 ? "-" : "") + (exact || !tilde ? "" : "~") + num + suffix[i];
        }
        return null;
    }

    // Decimals needed for 4 significant digits, never fewer than 2, never more than 12
    private static int decimalsFor(BigDecimal v) {
        BigDecimal a = v.abs();
        int integerDigits = a.precision() - a.scale(); // 0.0143 -> -1, 1.23 -> 1, 250 -> 3
        return Math.min(MAX_DECIMALS, Math.max(MIN_DECIMALS, SIG_DIGITS - integerDigits));
    }

    private static String grouped(BigDecimal v, Locale loc) {
        BigDecimal s = v.setScale(decimalsFor(v), RoundingMode.HALF_UP).stripTrailingZeros();
        // Whole numbers show no decimals, anything else shows at least 2 ("250,50")
        int frac = s.scale() <= 0 ? 0 : Math.max(s.scale(), MIN_DECIMALS);
        return groupedFixed(s, frac, loc);
    }

    private static String groupedFixed(BigDecimal v, int frac, Locale loc) {
        DecimalFormat df = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(loc));
        df.setRoundingMode(RoundingMode.HALF_UP);
        df.setMinimumFractionDigits(frac);
        df.setMaximumFractionDigits(frac);
        return df.format(v);
    }

    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
