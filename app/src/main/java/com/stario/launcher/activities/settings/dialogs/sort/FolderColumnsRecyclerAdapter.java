/*
 * Copyright (C) 2026 thedhamibro
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.activities.settings.dialogs.sort;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.apps.FolderSizes;
import com.stario.launcher.themes.ThemedActivity;

class FolderColumnsRecyclerAdapter extends RecyclerView.Adapter<FolderColumnsRecyclerAdapter.ViewHolder> {
    private final View.OnClickListener listener;
    private final ThemedActivity activity;

    FolderColumnsRecyclerAdapter(ThemedActivity activity, View.OnClickListener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final TextView label;
        private final View check;

        ViewHolder(View itemView) {
            super(itemView);

            label = itemView.findViewById(R.id.label);
            check = itemView.findViewById(R.id.check);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder viewHolder, int position) {
        int columns = FolderSizes.MIN_COLUMNS + position;
        boolean selected = columns == FolderSizes.getColumns(activity.getApplicationContext());

        viewHolder.label.setText(String.valueOf(columns));
        viewHolder.check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        viewHolder.itemView.setSelected(selected);

        viewHolder.itemView.setOnClickListener(view -> {
            FolderSizes.setColumns(activity.getApplicationContext(), columns);
            notifyItemRangeChanged(0, getItemCount());

            listener.onClick(view);
        });
    }

    @Override
    public int getItemCount() {
        return FolderSizes.MAX_COLUMNS - FolderSizes.MIN_COLUMNS + 1;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup container, int viewType) {
        return new ViewHolder(LayoutInflater.from(activity)
                .inflate(R.layout.sort_mode_item, container, false));
    }
}
