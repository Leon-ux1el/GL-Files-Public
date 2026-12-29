package com.gl.files;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TransferProgressView extends LinearLayout {
    private final Ring ring;
    private final TextView percentage, phase, detail, path;

    TransferProgressView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(8), dp(4), dp(8), dp(12));

        FrameLayout indicator = new FrameLayout(context);
        ring = new Ring(context);
        indicator.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        percentage = label(24, Ui.colors.text);
        percentage.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        indicator.addView(percentage, new FrameLayout.LayoutParams(-1, -1));
        addView(indicator, new LayoutParams(dp(112), dp(112)));

        phase = label(15, Ui.colors.text);
        detail = label(13, Ui.colors.muted);
        path = label(13, Ui.colors.link);
        addLabel(phase, 12);
        addLabel(detail, 4);
        addLabel(path, 8);
    }

    void update(int percent, String status, String summary, String currentPath) {
        ring.percent = percent;
        ring.invalidate();
        percentage.setText(percent < 0 ? "…" : percent + "%");
        showLabel(phase, status);
        showLabel(detail, summary);
        showLabel(path, currentPath);
    }

    private void showLabel(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
        view.setVisibility(text.isEmpty() ? GONE : VISIBLE);
    }

    private TextView label(int size, int color) {
        TextView label = new TextView(getContext());
        label.setTextSize(size);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER);
        return label;
    }

    private void addLabel(TextView label, int topMargin) {
        LayoutParams params = new LayoutParams(-1, -2);
        params.topMargin = dp(topMargin);
        addView(label, params);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class Ring extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int percent;

        Ring(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(7));
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float edge = dp(5);
            paint.setColor(Ui.colors.highlight);
            canvas.drawArc(edge, edge, getWidth() - edge, getHeight() - edge, -90, 360, false, paint);
            if (percent > 0) {
                paint.setColor(Ui.colors.accent);
                canvas.drawArc(edge, edge, getWidth() - edge, getHeight() - edge,
                        -90, 3.6f * percent, false, paint);
            }
        }
    }
}
