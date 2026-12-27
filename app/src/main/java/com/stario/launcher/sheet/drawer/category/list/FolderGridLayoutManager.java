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

package com.stario.launcher.sheet.drawer.category.list;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.apps.FolderSizes;

/**
 * Vertical grid of square cells, with tiles that can take more than one.
 * There are only a few folders, so all of them are laid out and none is
 * recycled while scrolling. This keeps the scroll offset and range exact.
 */
public class FolderGridLayoutManager extends RecyclerView.LayoutManager {
    private final SizeLookup sizeLookup;
    private final int columns;

    private int pendingPosition;
    private int contentHeight;
    private int scrollOffset;

    public FolderGridLayoutManager(int columns, @NonNull SizeLookup sizeLookup) {
        this.columns = Math.max(1, columns);
        this.sizeLookup = sizeLookup;
        this.pendingPosition = RecyclerView.NO_POSITION;
        this.contentHeight = 0;
        this.scrollOffset = 0;
    }

    @Override
    public RecyclerView.LayoutParams generateDefaultLayoutParams() {
        return new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    @Override
    public boolean isAutoMeasureEnabled() {
        return true;
    }

    @Override
    public boolean supportsPredictiveItemAnimations() {
        return false;
    }

    @Override
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
        detachAndScrapAttachedViews(recycler);

        int availableWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        int cellSize = availableWidth / columns;
        // never ask for more than what the adapter has reported
        int count = state.getItemCount();

        if (count == 0 || cellSize <= 0) {
            contentHeight = 0;
            scrollOffset = 0;

            return;
        }

        GridPacker packer = new GridPacker(columns);
        for (int position = 0; position < count; position++) {
            FolderSizes.Size size = sizeLookup.getSize(position);

            packer.add(size.width, size.height);
        }

        contentHeight = packer.getRowCount() * cellSize;

        if (pendingPosition >= 0 && pendingPosition < count) {
            GridPacker.Tile tile = packer.get(pendingPosition);

            scrollOffset = Math.min(tile.row * cellSize, Math.max(scrollOffset,
                    (tile.row + tile.height) * cellSize - getVisibleHeight()));
        }

        scrollOffset = clampOffset(scrollOffset);

        // the cells might not fill the whole width
        int start = getPaddingLeft() + (availableWidth - cellSize * columns) / 2;
        int top = getPaddingTop() - scrollOffset;
        boolean mirrored = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;

        for (int position = 0; position < count; position++) {
            GridPacker.Tile tile = packer.get(position);
            View view = recycler.getViewForPosition(position);

            int column = mirrored ? columns - tile.column - tile.width : tile.column;
            int width = tile.width * cellSize;
            int height = tile.height * cellSize;
            int tileLeft = start + column * cellSize;
            int tileTop = top + tile.row * cellSize;

            addView(view);
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            layoutDecorated(view, tileLeft, tileTop, tileLeft + width, tileTop + height);
        }
    }

    @Override
    public void onLayoutCompleted(RecyclerView.State state) {
        super.onLayoutCompleted(state);

        pendingPosition = RecyclerView.NO_POSITION;
    }

    private int getVisibleHeight() {
        return Math.max(0, getHeight() - getPaddingTop() - getPaddingBottom());
    }

    private int clampOffset(int offset) {
        return Math.max(0, Math.min(offset, contentHeight - getVisibleHeight()));
    }

    // also true if everything fits, pulling the list closes the drawer
    @Override
    public boolean canScrollVertically() {
        return true;
    }

    @Override
    public int scrollVerticallyBy(int dy, RecyclerView.Recycler recycler, RecyclerView.State state) {
        int target = clampOffset(scrollOffset + dy);
        int scrolled = target - scrollOffset;

        scrollOffset = target;
        offsetChildrenVertical(-scrolled);

        return scrolled;
    }

    @Override
    public void scrollToPosition(int position) {
        pendingPosition = position;

        requestLayout();
    }

    @Override
    public int computeVerticalScrollOffset(@NonNull RecyclerView.State state) {
        return scrollOffset;
    }

    @Override
    public int computeVerticalScrollRange(@NonNull RecyclerView.State state) {
        return contentHeight;
    }

    @Override
    public int computeVerticalScrollExtent(@NonNull RecyclerView.State state) {
        return getVisibleHeight();
    }

    public interface SizeLookup {
        /**
         * @return Size of the tile at the given adapter position, in grid cells
         */
        @NonNull
        FolderSizes.Size getSize(int position);
    }
}
