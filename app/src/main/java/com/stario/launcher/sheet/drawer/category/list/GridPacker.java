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

import java.util.ArrayList;
import java.util.List;

/**
 * Places tiles one after the other in the first free rectangle, row by row.
 * A tile only depends on the ones added before it, so adding, resizing
 * or removing a tile never moves an earlier one.
 */
final class GridPacker {
    private final List<boolean[]> occupied;
    private final List<Tile> tiles;
    private final int columns;

    GridPacker(int columns) {
        this.columns = Math.max(1, columns);
        this.occupied = new ArrayList<>();
        this.tiles = new ArrayList<>();
    }

    /**
     * Tiles wider than the grid are narrowed to fit.
     */
    void add(int width, int height) {
        Tile tile = find(width, height);

        occupy(tile);
        tiles.add(tile);
    }

    /**
     * @return Where a tile would be placed if it was added next
     */
    Tile find(int width, int height) {
        width = Math.max(1, Math.min(width, columns));
        height = Math.max(1, height);

        for (int row = 0; ; row++) {
            for (int column = 0; column + width <= columns; column++) {
                if (isFree(column, row, width, height)) {
                    return new Tile(column, row, width, height);
                }
            }
        }
    }

    private boolean isFree(int column, int row, int width, int height) {
        // rows that do not exist yet are empty
        for (int y = row; y < Math.min(row + height, occupied.size()); y++) {
            for (int x = column; x < column + width; x++) {
                if (occupied.get(y)[x]) {
                    return false;
                }
            }
        }

        return true;
    }

    private void occupy(Tile tile) {
        while (occupied.size() < tile.row + tile.height) {
            occupied.add(new boolean[columns]);
        }

        for (int y = tile.row; y < tile.row + tile.height; y++) {
            for (int x = tile.column; x < tile.column + tile.width; x++) {
                occupied.get(y)[x] = true;
            }
        }
    }

    Tile get(int index) {
        return tiles.get(index);
    }

    int size() {
        return tiles.size();
    }

    int getRowCount() {
        return occupied.size();
    }

    static final class Tile {
        final int column;
        final int row;
        final int width;
        final int height;

        private Tile(int column, int row, int width, int height) {
            this.column = column;
            this.row = row;
            this.width = width;
            this.height = height;
        }
    }
}
