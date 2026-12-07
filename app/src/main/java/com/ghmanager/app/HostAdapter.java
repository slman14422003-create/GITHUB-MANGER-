package com.ghmanager.app;

import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

final class HostAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private final View host;

    HostAdapter(View host) {
        this.host = host;
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        if (host.getParent() instanceof ViewGroup) ((ViewGroup) host.getParent()).removeView(host);
        host.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(host) {
        };
        h.setIsRecyclable(false);
        return h;
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
    }

    @Override
    public int getItemCount() {
        return 1;
    }
}
