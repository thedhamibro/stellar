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
 * What a folder tile shows: how its icons are arranged, how many of them there are,
 * and how many can be launched without opening the folder.
 */
final class FolderFace {
    private static final int SMALL_COLUMNS = 2;
    private static final int SMALL_ROWS = 2;

    private static final FolderFace EMPTY = new FolderFace(1, 1, 0, 0, 0);

    final int columns;
    final int rows;
    final int visible;
    final int launchable;
    /**
     * Apps left out. If there are any, their count takes the last slot.
     */
    final int overflow;

    private FolderFace(int columns, int rows, int visible, int launchable, int overflow) {
        this.columns = columns;
        this.rows = rows;
        this.visible = visible;
        this.launchable = launchable;
        this.overflow = overflow;
    }

    /**
     * @return {@code true} for a tile of a single cell, which only shows a preview of the folder
     */
    static boolean isSmall(int width, int height) {
        return width <= 1 && height <= 1;
    }

    /**
     * @param width      Tile width, in grid cells
     * @param height     Tile height, in grid cells
     * @param areaWidth  Width available for icons, in pixels
     * @param areaHeight Height available for icons, in pixels
     * @param slotSize   Preferred size of an icon slot, in pixels
     * @param maxSlotSize Size from which a larger slot makes no difference, in pixels
     * @param appCount   Number of apps in the folder
     */
    static FolderFace of(int width, int height, int areaWidth, int areaHeight,
                         int slotSize, int maxSlotSize, int appCount) {
        if (areaWidth <= 0 || areaHeight <= 0 || slotSize <= 0) {
            return EMPTY;
        }

        // the icons are too small to aim at, the whole tile opens the folder
        if (isSmall(width, height)) {
            // a single app fills the tile
            if (appCount == 1) {
                return new FolderFace(1, 1, 1, 0, 0);
            }

            return new FolderFace(SMALL_COLUMNS, SMALL_ROWS,
                    Math.min(appCount, SMALL_COLUMNS * SMALL_ROWS), 0, 0);
        }

        int columns = Math.max(1, Math.round((float) areaWidth / slotSize));
        int rows = Math.max(1, areaHeight / slotSize);
        int slots = columns * rows;

        if (appCount <= slots) {
            return fill(columns, rows, areaWidth, areaHeight, maxSlotSize, appCount);
        }

        int visible = slots - 1;

        return new FolderFace(columns, rows, visible, visible, appCount - visible);
    }

    /**
     * Everything fits, so the slots grow until they take all the space.
     */
    private static FolderFace fill(int maxColumns, int maxRows, int areaWidth, int areaHeight,
                                   int maxSlotSize, int appCount) {
        FolderFace best = EMPTY;
        int bestSize = 0;

        for (int columns = 1; columns <= Math.min(maxColumns, appCount); columns++) {
            int rows = (appCount + columns - 1) / columns;

            if (rows > maxRows) {
                continue;
            }

            int size = Math.min(areaWidth / columns, areaHeight / rows);
            // larger icons first, then fewer gaps, then more space around the icons
            int difference = Math.min(size, maxSlotSize) - Math.min(bestSize, maxSlotSize);

            if (difference == 0) {
                difference = best.columns * best.rows - columns * rows;
            }

            if (difference == 0) {
                difference = size - bestSize;
            }

            if (bestSize == 0 || difference >= 0) {
                best = new FolderFace(columns, rows, appCount, appCount, 0);
                bestSize = size;
            }
        }

        return best;
    }
}
