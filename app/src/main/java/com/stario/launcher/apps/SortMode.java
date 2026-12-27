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

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;

/**
 * How apps are ordered in every folder
 */
public enum SortMode {
    MOST_USED(R.string.most_used),
    ALPHABETICAL(R.string.sort_alphabetical),
    CUSTOM(R.string.sort_custom);

    private static final String FOLDER_SORT = "com.stario.FOLDER_SORT";

    @StringRes
    public final int label;

    SortMode(@StringRes int label) {
        this.label = label;
    }

    @NonNull
    public static SortMode getSaved(@NonNull Stario stario) {
        String name = stario.getSharedPreferences(Entry.DRAWER)
                .getString(FOLDER_SORT, null);

        for (SortMode mode : values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }

        // what folders did before there was a choice
        return CUSTOM;
    }

    public void save(@NonNull Stario stario) {
        stario.getSharedPreferences(Entry.DRAWER)
                .edit()
                .putString(FOLDER_SORT, name())
                .apply();
    }
}
