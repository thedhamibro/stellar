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

    private GridPacker packer;
    private int pendingPosition;
    private int contentHeight;
    private int scrollOffset;
    private int gridStart;
    private int cellSize;
    private int columns;

    public FolderGridLayoutManager(int columns, @NonNull SizeLookup sizeLookup) {
        this.columns = Math.max(1, columns);
        this.sizeLookup = sizeLookup;
        this.packer = new GridPacker(this.columns);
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
        // never ask for more than what the adapter has reported
        int count = state.getItemCount();

        cellSize = availableWidth / columns;
        packer = new GridPacker(columns);

        if (count == 0 || cellSize <= 0) {
            contentHeight = 0;
            scrollOffset = 0;

            return;
        }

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
        gridStart = getPaddingLeft() + (availableWidth - cellSize * columns) / 2;
        int top = getPaddingTop() - scrollOffset;
        boolean mirrored = isMirrored();

        for (int position = 0; position < count; position++) {
            GridPacker.Tile tile = packer.get(position);
            View view = recycler.getViewForPosition(position);

            int column = mirrored ? columns - tile.column - tile.width : tile.column;
            int width = tile.width * cellSize;
            int height = tile.height * cellSize;
            int tileLeft = gridStart + column * cellSize;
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

    int getColumnCount() {
        return columns;
    }

    void setColumnCount(int columns) {
        columns = Math.max(1, columns);

        if (this.columns != columns) {
            this.columns = columns;
            // the old places mean nothing until the next layout
            this.packer = new GridPacker(columns);

            requestLayout();
        }
    }

    int getCellSize() {
        return cellSize;
    }

    /**
     * Starts a resize of a tile, limited by the space between it and the edge of the grid.
     */
    @NonNull
    GridResize startResize(@NonNull View tile, boolean fromLeft) {
        int width = Math.round((float) tile.getWidth() / cellSize);
        int height = Math.round((float) tile.getHeight() / cellSize);
        int column = Math.round((float) (tile.getLeft() - gridStart) / cellSize);

        return new GridResize(fromLeft, width, height,
                Math.min(fromLeft ? column + width : columns - column, FolderSizes.MAX_SIZE),
                FolderSizes.MAX_SIZE, cellSize);
    }

    private boolean isMirrored() {
        return getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    /**
     * Lays the tiles out again after one was resized. The others slide
     * to their new places and the resized one stays on screen.
     */
    void onTileResized(int position) {
        requestSimpleAnimationsInNextLayout();
        scrollToPosition(position);
    }

    /**
     * @param position     Position of the dragged tile
     * @param first        First position the tile can move to
     * @param tile         View of the dragged tile
     * @param translationX Horizontal distance from where the tile is laid out
     * @param translationY Vertical distance from where the tile is laid out
     * @return The position that puts the tile closest to where it is held
     */
    int findTarget(int position, int first, @NonNull View tile,
                   float translationX, float translationY) {
        int count = packer.size();

        // the folders changed and are not laid out yet
        if (count != getItemCount() || cellSize <= 0) {
            return position;
        }

        int[] widths = new int[count];
        int[] heights = new int[count];

        for (int index = 0; index < count; index++) {
            widths[index] = packer.get(index).width;
            heights[index] = packer.get(index).height;
        }

        float column = (tile.getLeft() + translationX - gridStart) / cellSize;
        float row = (tile.getTop() + translationY - getPaddingTop() + scrollOffset) / cellSize;

        if (isMirrored()) {
            column = columns - column - (float) tile.getWidth() / cellSize;
        }

        return GridReorder.findTarget(columns, widths, heights, position, first, column, row);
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
