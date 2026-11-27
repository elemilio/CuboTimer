package es.emilio.cubotimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Superficie táctil dividida en dos "pads" (mano izquierda / derecha), como un stackmat. */
final class StackmatPad extends View {

    interface Listener {
        void onPads(boolean left, boolean right, boolean downEvent, long eventTime);
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    private Listener listener;
    private boolean twoHands = true;
    private boolean hidden;
    private boolean left, right;
    private int tint = 0xFFFFFFFF;

    StackmatPad(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.5f * density);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(12 * c.getResources().getDisplayMetrics().scaledDensity);
        label.setColor(0x55FFFFFF);
        label.setLetterSpacing(0.15f);
    }

    void setListener(Listener l) { listener = l; }

    void setTwoHands(boolean v) { twoHands = v; invalidate(); }

    void setHidden(boolean v) { hidden = v; invalidate(); }

    void setTint(int color) { tint = color; invalidate(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int skip = -1;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) skip = e.getActionIndex();
        boolean l = false, r = false;
        if (action != MotionEvent.ACTION_CANCEL) {
            float half = getWidth() / 2f;
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (i == skip) continue;
                if (e.getX(i) < half) l = true; else r = true;
            }
        }
        boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
        if (action == MotionEvent.ACTION_MOVE && l == left && r == right) return true;
        left = l;
        right = r;
        invalidate();
        if (listener != null) listener.onPads(l, r, down, e.getEventTime());
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (hidden) return;
        float w = getWidth(), h = getHeight();
        float g = 8 * density, rad = 28 * density;
        if (twoHands) {
            drawPad(c, g, g, w / 2 - g / 2, h - g, rad, left, "IZQUIERDA");
            drawPad(c, w / 2 + g / 2, g, w - g, h - g, rad, right, "DERECHA");
        } else {
            drawPad(c, g, g, w - g, h - g, rad, left || right, "");
        }
    }

    private void drawPad(Canvas c, float l, float t, float r, float b, float rad, boolean pressed, String text) {
        rect.set(l, t, r, b);
        fill.setColor(pressed ? (tint & 0x00FFFFFF) | 0x40000000 : 0x0DFFFFFF);
        c.drawRoundRect(rect, rad, rad, fill);
        stroke.setColor(pressed ? (tint & 0x00FFFFFF) | 0xAA000000 : 0x1FFFFFFF);
        c.drawRoundRect(rect, rad, rad, stroke);
        if (!text.isEmpty()) c.drawText(text, (l + r) / 2, b - 18 * density, label);
    }
}
