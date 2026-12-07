package com.ghmanager.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Gantt-style bars for jobs and steps of one workflow run. */
final class GanttView extends View {
    private final StepTimeline.Model model;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int rowH;
    private final int pad;
    private final int cOk;
    private final int cBad;
    private final int cWarn;
    private final int cNone;
    private final int cText;

    GanttView(Context c, StepTimeline.Model model) {
        super(c);
        this.model = model;
        rowH = Ui.dp(c, 24);
        pad = Ui.dp(c, 8);
        cOk = Ui.color(c, R.color.ok);
        cBad = Ui.color(c, R.color.bad);
        cWarn = Ui.color(c, R.color.warn);
        cNone = Ui.color(c, R.color.text_secondary);
        cText = Ui.color(c, R.color.text_primary);
        text.setTextSize(Ui.dp(c, 11));
        axis.setTextSize(Ui.dp(c, 10));
        axis.setColor(cNone);
    }

    private int stateColor(int s) {
        switch (s) {
            case ChecksSummary.OK:
                return cOk;
            case ChecksSummary.FAIL:
                return cBad;
            case ChecksSummary.PENDING:
                return cWarn;
            default:
                return cNone;
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int height = model.lanes.size() * rowH + rowH + pad;
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 200), w), height);
    }

    @Override
    protected void onDraw(Canvas cv) {
        super.onDraw(cv);
        float left = pad;
        float width = getWidth() - 2f * pad;
        float span = model.span();
        float y = 0;
        for (StepTimeline.Lane l : model.lanes) {
            float x0 = left + width * (l.start - model.t0) / span;
            float x1 = left + width * (l.end - model.t0) / span;
            if (x1 - x0 < Ui.dp(getContext(), 2)) x1 = x0 + Ui.dp(getContext(), 2);
            float top = y + (l.job ? Ui.dp(getContext(), 3) : Ui.dp(getContext(), 7));
            float bottom = y + rowH - (l.job ? Ui.dp(getContext(), 3) : Ui.dp(getContext(), 7));
            bar.setColor(stateColor(l.state));
            bar.setAlpha(l.job ? 255 : 170);
            rect.set(x0, top, x1, bottom);
            cv.drawRoundRect(rect, Ui.dp(getContext(), 3), Ui.dp(getContext(), 3), bar);
            text.setColor(cText);
            text.setFakeBoldText(l.job);
            String label = l.label + "  " + Fmt.duration(l.duration());
            float tx = x0;
            float tw = text.measureText(label);
            if (tx + tw > getWidth() - pad) tx = Math.max(pad, getWidth() - pad - tw);
            cv.drawText(label, tx, y + rowH / 2f + text.getTextSize() / 3f - (l.job ? 0 : 0), text);
            y += rowH;
        }
        cv.drawText(Fmt.duration(model.span()), left, y + rowH * 0.7f, axis);
    }
}
