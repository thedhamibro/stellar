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
 * Picks the new index of a dragged tile.
 */
final class GridReorder {
    private static final float TOLERANCE = 0.001f;

    private GridReorder() {
    }

    /**
     * Tries every index and picks the one that puts the tile closest to where it is held.
     * The tile only moves for a strictly better place, so the result is stable: asking
     * again after the move returns the same index.
     *
     * @param widths  Tile widths in the current order, in grid cells
     * @param heights Tile heights in the current order, in grid cells
     * @param from    Current index of the dragged tile
     * @param first   First index the tile can move to, the ones before it are fixed
     * @param column  Column where the start of the tile is held, can be between two cells
     * @param row     Row where the top of the tile is held, can be between two cells
     * @return The new index, or {@code from} if there is no better one
     */
    static int findTarget(int columns, int[] widths, int[] heights,
                          int from, int first, float column, float row) {
        int count = widths.length;

        if (from < first || from >= count) {
            return from;
        }

        // The place of a tile only depends on the ones before it. Adding the other
        // tiles one by one and checking where the dragged one would go is enough.
        GridPacker others = new GridPacker(columns);
        float[] distances = new float[count];

        for (int index = 0, other = 0; index < count; index++, other++) {
            if (index >= first) {
                GridPacker.Tile tile = others.find(widths[from], heights[from]);
                float x = tile.column - column;
                float y = tile.row - row;

                distances[index] = x * x + y * y;
            }

            if (other == from) {
                other++;
            }

            if (other < count) {
                others.add(widths[other], heights[other]);
            }
        }

        int target = from;

        // the nearest index wins between equal places, it moves fewer tiles
        for (int offset = 1; offset < count; offset++) {
            for (int index = from - offset; index <= from + offset; index += 2 * offset) {
                if (index >= first && index < count
                        && distances[index] < distances[target] - TOLERANCE) {
                    target = index;
                }
            }
        }

        return target;
    }
}
