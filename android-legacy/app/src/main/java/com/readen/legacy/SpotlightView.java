package com.readen.legacy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class SpotlightView extends View {

    private final Paint dimPaint = new Paint();
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF holeRect = new RectF();
    private boolean hasHole = false;
    private float cornerRadiusPx;

    public SpotlightView(Context context) {
        super(context);
        init();
    }

    public SpotlightView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        dimPaint.setColor(0xB8000000);
        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        strokePaint.setColor(0xD9FFFFFF);
        strokePaint.setStyle(Paint.Style.STROKE);
        float density = getResources().getDisplayMetrics().density;
        strokePaint.setStrokeWidth(2f * density);
        cornerRadiusPx = 14f * density;
    }

    public void setHighlightRect(RectF rect) {
        if (rect == null) {
            hasHole = false;
        } else {
            holeRect.set(rect);
            hasHole = true;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), dimPaint);
        if (hasHole) {
            canvas.drawRoundRect(holeRect, cornerRadiusPx, cornerRadiusPx, clearPaint);
            canvas.drawRoundRect(holeRect, cornerRadiusPx, cornerRadiusPx, strokePaint);
        }
    }
}
