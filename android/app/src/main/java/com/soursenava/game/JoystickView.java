package com.soursenava.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class JoystickView extends View {
    public interface OnMoveListener {
        void onMove(float forward, float strafe);
        void onRelease();
    }

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private OnMoveListener listener;
    private float centerX;
    private float centerY;
    private float radius = 80f;
    private float knobRadius = 36f;
    private float knobX;
    private float knobY;
    private int activePointerId = -1;

    public JoystickView(Context context) {
        super(context);
        init();
    }

    public JoystickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        basePaint.setColor(0x60000000);
        basePaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(0x90666666);
        knobPaint.setStyle(Paint.Style.FILL);
        setFocusable(true);
    }

    public void setOnMoveListener(OnMoveListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w / 2f;
        centerY = h / 2f;
        radius = Math.min(w, h) * 0.38f;
        knobRadius = radius * 0.45f;
        knobX = centerX;
        knobY = centerY;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawCircle(centerX, centerY, radius, basePaint);
        canvas.drawCircle(knobX, knobY, knobRadius, knobPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            activePointerId = event.getPointerId(0);
            updateKnob(event.getX(0), event.getY(0));
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            int index = event.findPointerIndex(activePointerId);
            if (index >= 0) {
                updateKnob(event.getX(index), event.getY(index));
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || (action == MotionEvent.ACTION_POINTER_UP
                && event.getPointerId(event.getActionIndex()) == activePointerId)) {
            releaseKnob();
            performClick();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void updateKnob(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance > radius) {
            dx = dx / distance * radius;
            dy = dy / distance * radius;
            distance = radius;
        }
        knobX = centerX + dx;
        knobY = centerY + dy;
        float forward = distance < 8 ? 0 : -dy / radius;
        float strafe = distance < 8 ? 0 : dx / radius;
        if (listener != null) {
            listener.onMove(forward, strafe);
        }
        invalidate();
    }

    private void releaseKnob() {
        activePointerId = -1;
        knobX = centerX;
        knobY = centerY;
        if (listener != null) {
            listener.onRelease();
        }
        invalidate();
    }
}
