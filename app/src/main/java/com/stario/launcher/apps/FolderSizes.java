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

package com.stario.launcher.apps;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Folder tile sizes, saved as "2x2" by category identifier. They are kept apart
 * from the folder order because saving the order clears its whole store.
 */
public final class FolderSizes {
    /**
     * Largest width or height that can be saved
     */
    public static final int MAX_SIZE = 9;

    public static final int MIN_COLUMNS = 3;
    public static final int MAX_COLUMNS = 6;

    private static final String FOLDER_COLUMNS = "com.stario.FOLDER_COLUMNS";
    private static final int DEFAULT_COLUMNS = 4;

    private static final Pattern FORMAT = Pattern.compile("([1-9])x([1-9])");
    private static final Size DEFAULT = new Size(1, 1);
    private static final Size DEFAULT_MOST_USED = new Size(4, 2);

    private final SharedPreferences preferences;

    public FolderSizes(@NonNull Stario stario) {
        this.preferences = stario.getSharedPreferences(Entry.CATEGORY_SIZES);
    }

    /**
     * @return Number of columns the folder grid has in portrait
     */
    public static int getColumns(@NonNull Stario stario) {
        int columns = stario.getSharedPreferences(Entry.DRAWER)
                .getInt(FOLDER_COLUMNS, DEFAULT_COLUMNS);

        return Math.max(MIN_COLUMNS, Math.min(columns, MAX_COLUMNS));
    }

    public static void setColumns(@NonNull Stario stario, int columns) {
        stario.getSharedPreferences(Entry.DRAWER)
                .edit()
                .putInt(FOLDER_COLUMNS, columns)
                .apply();
    }

    /**
     * @return The saved size, in grid cells. It can be wider than the grid.
     */
    @NonNull
    public Size get(@NonNull Category category) {
        String saved = preferences.getString(category.identifier.toString(), null);

        if (saved != null) {
            Matcher matcher = FORMAT.matcher(saved);

            if (matcher.matches()) {
                return new Size(Integer.parseInt(matcher.group(1)),
                        Integer.parseInt(matcher.group(2)));
            }
        }

        return category.isVirtual() ? DEFAULT_MOST_USED : DEFAULT;
    }

    public void set(@NonNull Category category, @NonNull Size size) {
        preferences.edit()
                .putString(category.identifier.toString(), size.width + "x" + size.height)
                .apply();
    }

    public static final class Size {
        public final int width;
        public final int height;

        /**
         * @param width  Width in grid cells, from 1 to {@link #MAX_SIZE}
         * @param height Height in grid cells, from 1 to {@link #MAX_SIZE}
         */
        public Size(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }
}
