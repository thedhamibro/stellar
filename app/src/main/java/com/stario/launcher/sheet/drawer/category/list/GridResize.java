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

/**
 * Size of a tile while one of its bottom corners is dragged, snapped to the nearest cell.
 * The opposite top corner stays in place.
 */
final class GridResize {
    /**
     * {@code true} if the bottom left corner is dragged, {@code false} for the bottom right one
     */
    final boolean fromLeft;

    private final int initialWidth;
    private final int initialHeight;
    private final int maxWidth;
    private final int maxHeight;
    private final int cellSize;

    private int width;
    private int height;

    /**
     * Sizes are in grid cells, except for the size of a cell which is in pixels.
     */
    GridResize(boolean fromLeft, int width, int height,
               int maxWidth, int maxHeight, int cellSize) {
        this.fromLeft = fromLeft;
        this.initialWidth = width;
        this.initialHeight = height;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
        this.cellSize = Math.max(1, cellSize);
        this.width = width;
        this.height = height;
    }

    /**
     * @param dx Horizontal distance from where the drag started, in pixels
     * @param dy Vertical distance from where the drag started, in pixels
     * @return {@code true} if the size changed since the last call
     */
    boolean update(float dx, float dy) {
        int newWidth = snap(initialWidth, fromLeft ? -dx : dx, maxWidth);
        int newHeight = snap(initialHeight, dy, maxHeight);

        if (newWidth == width && newHeight == height) {
            return false;
        }

        width = newWidth;
        height = newHeight;

        return true;
    }

    private int snap(int initial, float distance, int max) {
        return Math.max(1, Math.min(Math.round(initial + distance / cellSize), max));
    }

    int getWidth() {
        return width;
    }

    int getHeight() {
        return height;
    }

    /**
     * @return {@code true} if the size is not the one the drag started with
     */
    boolean isChanged() {
        return width != initialWidth || height != initialHeight;
    }
}
