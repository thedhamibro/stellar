/*
 * Copyright (C) 2025 Răzvan Albu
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

package com.stario.launcher.sheet.drawer.category.list;

import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.apps.Category;
import com.stario.launcher.apps.FolderSizes;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.sheet.drawer.RecyclerApplicationAdapter;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.icons.AdaptiveIconView;

import java.util.function.Supplier;

public class FolderListItemAdapter extends RecyclerApplicationAdapter {
    // the icons already have an empty margin for their shadow, more is too much on small tiles
    private static final int SMALL_ICON_MARGIN_DP = 0;
    private static final int ICON_MARGIN_DP = 4;
    private static final int MAX_ICON_SIZE_DP = 84;
    private static final int SLOT_SIZE_DP = 56;

    private Category.CategoryItemListener listener;
    private RecyclerView recyclerView;
    private FolderSizes.Size size;
    private Category category;
    private int areaHeight;
    private int areaWidth;

    public FolderListItemAdapter(ThemedActivity activity) {
        super(activity);
    }

    /**
     * @param size Size of the folder's tile, in grid cells
     */
    @SuppressLint("NotifyDataSetChanged")
    public void setSize(@NonNull FolderSizes.Size size) {
        if (this.size == null || this.size.width != size.width
                || this.size.height != size.height) {
            this.size = size;

            notifyDataSetChanged();
        }
    }

    /**
     * Sets the space available for icons, in pixels. Nothing is shown until it is known.
     */
    @SuppressLint("NotifyDataSetChanged")
    public void setArea(int width, int height) {
        if (areaWidth != width || areaHeight != height) {
            areaWidth = width;
            areaHeight = height;

            notifyDataSetChanged();
        }
    }

    // not cached, the category can change before its listener is called
    @NonNull
    FolderFace getFace() {
        return FolderFace.of(size != null ? size.width : 1, size != null ? size.height : 1,
                areaWidth, areaHeight, Measurements.dpToPx(SLOT_SIZE_DP),
                Measurements.dpToPx(MAX_ICON_SIZE_DP + 2 * ICON_MARGIN_DP),
                category != null ? category.getSize() : 0);
    }

    int getSlotWidth() {
        return areaWidth / getFace().columns;
    }

    int getSlotHeight() {
        return areaHeight / getFace().rows;
    }

    @Override
    public void onBind(@NonNull ApplicationViewHolder viewHolder, int index) {
        super.onBind(viewHolder, index);

        ViewGroup.LayoutParams params = viewHolder.itemView.getLayoutParams();
        int height = getSlotHeight();

        if (params.height != height) {
            params.height = height;
            viewHolder.itemView.setLayoutParams(params);
        }

        boolean small = size == null || FolderFace.isSmall(size.width, size.height);
        int margin = Measurements.dpToPx(small ? SMALL_ICON_MARGIN_DP : ICON_MARGIN_DP);

        // the space left around the largest icons is the same on all sides
        margin = Math.max(margin, (Math.min(getSlotWidth(), height)
                - Measurements.dpToPx(MAX_ICON_SIZE_DP)) / 2);

        AdaptiveIconView icon = viewHolder.itemView.findViewById(R.id.icon);
        icon.setSizeRestricted(false);

        ViewGroup.MarginLayoutParams iconParams =
                (ViewGroup.MarginLayoutParams) icon.getLayoutParams();

        if (iconParams.topMargin != margin) {
            iconParams.setMargins(margin, margin, margin, margin);
            icon.setLayoutParams(iconParams);
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void setCategory(Category category) {
        if (this.category != category) {
            if (listener != null) {
                this.category.removeCategoryItemListener(listener);
            }

            this.category = category;

            notifyDataSetChanged();

            listener = new Category.CategoryItemListener() {
                @Override
                public void onInserted(LauncherApplication application) {
                    if (recyclerView != null) {
                        recyclerView.post(() -> notifyDataSetChanged());
                    }
                }

                @Override
                public void onRemoved(LauncherApplication application) {
                    if (recyclerView != null) {
                        recyclerView.post(() -> notifyDataSetChanged());
                    }
                }

                @Override
                public void onUpdated(LauncherApplication application) {
                    if (recyclerView != null) {
                        recyclerView.post(() -> notifyDataSetChanged());
                    }
                }

                @Override
                public void onSwapped(int index1, int index2) {
                    if (recyclerView != null) {
                        recyclerView.post(() -> notifyDataSetChanged());
                    }
                }

                @Override
                public void onRearranged() {
                    if (recyclerView != null) {
                        recyclerView.post(() -> notifyDataSetChanged());
                    }
                }
            };

            category.addCategoryItemListener(listener);
        }
    }

    protected class FolderItemViewHolder extends ApplicationViewHolder {
        @Override
        public View.OnClickListener getOnClickListener() {
            return view -> {
                int position = getAbsoluteAdapterPosition();
                if (position == RecyclerView.NO_POSITION) {
                    return;
                }

                if (position >= getFace().launchable) {
                    View folder = (View) itemView.getParent();

                    while (!(folder.getParent() instanceof RecyclerView)) {
                        folder = (View) folder.getParent();
                    }

                    folder.callOnClick();
                } else {
                    View.OnClickListener superListener = super.getOnClickListener();

                    if (superListener != null) {
                        superListener.onClick(view);
                    }
                }
            };
        }

        @Override
        public View.OnLongClickListener getOnLongClickListener() {
            return null;
        }
    }

    @Override
    protected Supplier<ApplicationViewHolder> getHolderSupplier(int viewType) {
        return FolderItemViewHolder::new;
    }

    @Override
    protected int getLayout(int viewType) {
        return R.layout.folder_item;
    }

    @Override
    protected LauncherApplication getApplication(int index) {
        return category != null ? category.get(index) : LauncherApplication.FALLBACK_APP;
    }

    // the same app is also in its own folder, and shared elements are matched by name
    @Override
    protected String getTransitionName(@NonNull LauncherApplication application) {
        String name = super.getTransitionName(application);

        return category.isVirtual() ? name + category.identifier : name;
    }

    @Override
    protected boolean allowApplicationStateEditing() {
        return false;
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);

        this.recyclerView = recyclerView;
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        if (category != null && listener != null) {
            category.removeCategoryItemListener(listener);
        }

        this.recyclerView = null;
    }

    @Override
    public int getTotalItemCount() {
        return getFace().visible;
    }
}
