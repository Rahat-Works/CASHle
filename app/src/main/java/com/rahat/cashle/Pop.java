package com.rahat.cashle;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class Pop {
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable hideTask;
    private static TextView activePill;

    private Pop() {}

    public static void show(Context ctx, int resId) {
        show(ctx, ctx.getString(resId), 1800);
    }

    public static void show(Context ctx, String msg) {
        show(ctx, msg, 1800);
    }

    public static void showLong(Context ctx, int resId) {
        show(ctx, ctx.getString(resId), 3200);
    }

    private static void show(Context ctx, String msg, long durationMs) {
        Activity act = findActivity(ctx);
        if (act == null || act.isFinishing() || act.isDestroyed()) {
            Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
            return;
        }
        ViewGroup root = act.findViewById(android.R.id.content);
        if (root == null) return;
        if (hideTask != null) HANDLER.removeCallbacks(hideTask);
        if (activePill != null) {
            activePill.animate().cancel();
            if (activePill.getParent() instanceof ViewGroup) {
                ((ViewGroup) activePill.getParent()).removeView(activePill);
            }
        }
        float d = act.getResources().getDisplayMetrics().density;
        TextView pill = new TextView(act);
        pill.setText(msg);
        pill.setTextColor(0xFFFFFFFF);
        pill.setTextSize(14);
        pill.setPadding((int) (18 * d), (int) (10 * d), (int) (18 * d), (int) (10 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6222222);
        bg.setCornerRadius(20 * d);
        pill.setBackground(bg);
        pill.setElevation(6 * d);
        pill.setAlpha(0f);
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = (int) (72 * d);
        root.addView(pill, lp);
        activePill = pill;
        pill.animate().alpha(1f).setDuration(150).start();
        hideTask =
                () ->
                        pill.animate()
                                .alpha(0f)
                                .setDuration(220)
                                .withEndAction(
                                        () -> {
                                            if (pill.getParent() instanceof ViewGroup) {
                                                ((ViewGroup) pill.getParent()).removeView(pill);
                                            }
                                            if (activePill == pill) activePill = null;
                                        })
                                .start();
        HANDLER.postDelayed(hideTask, durationMs);
    }

    private static Activity findActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }
}
