package com.gatel.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class FieldGraphic extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String kind;
    private final Path plot = new Path();
    private float zoom = 1f;
    private boolean alternate;

    void zoomBy(float factor) {
        zoom = Math.max(1f, Math.min(2.5f, zoom * factor));
        invalidate();
    }

    void recenter() { zoom = 1f; invalidate(); }

    void toggleAppearance() { alternate = !alternate; invalidate(); }

    FieldGraphic(Context context, String kind) {
        super(context);
        this.kind = kind;
        setContentDescription(kind.equals("face") ? "Panduan posisi wajah, simulasi" : "Visualisasi " + kind + ", simulasi");
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.scale(getWidth() / 320f, getHeight() / 190f);
        if (kind.equals("face")) {
            canvas.drawColor(alternate ? 0xff214449 : 0xff102a27);
            ink.setColor(0xff34d399);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2);
            canvas.drawOval(103, 18, 217, 170, ink);
            canvas.drawRoundRect(91, 12, 229, 177, 12, 12, ink);
            ink.setStyle(Paint.Style.FILL);
        } else if (kind.equals("grafik")) {
            canvas.drawColor(0xffe4f3ed);
            ink.setStrokeWidth(3);
            ink.setColor(0xff0d6256);
            plot.reset();
            plot.moveTo(0, 118);
            plot.cubicTo(38, 130, 42, 36, 77, 68);
            plot.cubicTo(119, 115, 123, 128, 166, 70);
            plot.cubicTo(218, 19, 225, 135, 320, 51);
            ink.setStyle(Paint.Style.STROKE);
            canvas.drawPath(plot, ink);
            ink.setStyle(Paint.Style.FILL);
        } else {
            canvas.drawColor(alternate ? 0xffa5c6a6 : 0xffdce9df);
            canvas.scale(zoom, zoom, 160, 95);
            ink.setColor(0xffc3daca);
            canvas.drawRoundRect(15, 9, 80, 70, 12, 12, ink);
            canvas.drawRoundRect(185, 96, 302, 151, 12, 12, ink);
            ink.setColor(0xfffbfcfa);
            ink.setStrokeWidth(8);
            for (int x = 20; x < 360; x += 42) canvas.drawLine(x, 0, x - 35, 190, ink);
            for (int y = 20; y < 190; y += 30) canvas.drawLine(0, y, 320, y + 10, ink);
            ink.setColor(0x5510b981);
            canvas.drawCircle(151, 90, 46, ink);
            ink.setColor(0xff0d6256);
            ink.setStrokeWidth(5);
            if (kind.equals("rute")) {
                canvas.drawLine(48, 53, 109, 65, ink);
                canvas.drawLine(109, 65, 103, 132, ink);
                canvas.drawLine(103, 132, 216, 144, ink);
            }
            canvas.drawCircle(151, 90, 8, ink);
            ink.setColor(0xff2867bb);
            canvas.drawCircle(216, 144, 6, ink);
            ink.setColor(0xff182c28);
            ink.setTextSize(11);
            canvas.drawText("Kampus ITS", 115, 69, ink);
            canvas.drawText("Sukolilo", 244, 167, ink);
        }
        canvas.restore();
    }
}