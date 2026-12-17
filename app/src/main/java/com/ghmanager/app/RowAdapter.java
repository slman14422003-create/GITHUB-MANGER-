package com.ghmanager.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;


import java.util.ArrayList;
import java.util.List;

public class RowAdapter extends BaseAdapter {
    private final Context ctx;
    private final LayoutInflater inflater;
    private final List<Row> rows = new ArrayList<>();

    private int animatedUpTo = -1;
    private Decorator decorator;

    public interface Decorator {
        void decorate(View row, int position);
    }

    public void setDecorator(Decorator d) {
        decorator = d;
    }

    public RowAdapter(Context ctx) {
        this.ctx = ctx;
        this.inflater = LayoutInflater.from(ctx);
    }

    public void setRows(List<Row> newRows) {
        if (rows.isEmpty()) animatedUpTo = -1;
        rows.clear();
        rows.addAll(newRows);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public Object getItem(int position) {
        return rows.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView != null ? convertView : inflater.inflate(R.layout.item_row, parent, false);
        bind(ctx, v, rows.get(position));
        Row r = rows.get(position);
        Ui.shapeRow(ctx, v, position == 0, position == rows.size() - 1,
                r.checked ? R.color.accent_soft : R.color.surface);
        if (decorator != null) decorator.decorate(v, position);
        if (position > animatedUpTo && position < 10) {
            animatedUpTo = position;
            Ui.enter(v, position);
        } else {
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
        return v;
    }

    /** Fills an inflated item_row view. Shared by lists and by programmatic screens. */
    public static void bind(Context ctx, View v, Row r) {
        Ui.press(ctx, v.findViewById(R.id.card));
        ImageView icon = v.findViewById(R.id.icon);
        icon.setImageResource(r.icon);
        boolean colored = r.iconColor != 0;
        int tint = colored ? r.iconColor : Ui.color(ctx, R.color.text_primary);
        icon.setImageTintList(ColorStateList.valueOf(tint));
        GradientDrawable tile = new GradientDrawable();
        tile.setCornerRadius(Ui.radius(ctx, R.dimen.radius_s));
        tile.setColor(colored ? (tint & 0x00FFFFFF) | 0x24000000 : Ui.color(ctx, R.color.neutral_soft));
        icon.setBackground(tile);

        ImageView tick = v.findViewById(R.id.selTick);
        if (tick != null) {
            tick.setVisibility(r.selectable ? View.VISIBLE : View.GONE);
            tick.setImageResource(r.checked ? R.drawable.ic_select_on : R.drawable.ic_select_off);
        }

        ((TextView) v.findViewById(R.id.title)).setText(r.title);

        TextView sub = v.findViewById(R.id.sub);
        if (r.sub == null || r.sub.isEmpty()) {
            sub.setVisibility(View.GONE);
        } else {
            if (r.dot != 0) {
                android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF ");
                sb.setSpan(new android.text.style.ForegroundColorSpan(r.dot), 0, 1,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(r.sub);
                sub.setText(sb);
            } else {
                sub.setText(r.sub);
            }
            sub.setVisibility(View.VISIBLE);
        }

        TextView badge = v.findViewById(R.id.badge);
        if (r.badge == null || r.badge.isEmpty()) {
            badge.setVisibility(View.GONE);
        } else {
            badge.setText(r.badge);
            badge.setTextColor(r.badgeColor);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(Ui.radius(ctx, R.dimen.radius_pill));
            g.setColor((r.badgeColor & 0x00FFFFFF) | 0x26000000);
            badge.setBackground(g);
            badge.setVisibility(View.VISIBLE);
        }

        v.findViewById(R.id.lock).setVisibility(r.lock ? View.VISIBLE : View.GONE);
        v.findViewById(R.id.chevron).setVisibility(r.chevron ? View.VISIBLE : View.INVISIBLE);
    }
}
