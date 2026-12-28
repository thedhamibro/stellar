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

import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shows the most opened apps of all categories. The apps stay in their own category,
 * this one is never saved and is not part of {@link CategoryManager#getAll()}.
 */
final class MostUsedCategory extends Category {
    private static final UUID IDENTIFIER =
            UUID.nameUUIDFromBytes("com.stario.MOST_USED".getBytes());
    private static final int MAX_SIZE = 10;
    private static final String SHOWN = "com.stario.SHOW_MOST_USED";

    MostUsedCategory() {
        super(IDENTIFIER);
    }

    static boolean isShown(Stario stario) {
        return stario.getSharedPreferences(Entry.DRAWER).getBoolean(SHOWN, true);
    }

    static void setShown(Stario stario, boolean shown) {
        stario.getSharedPreferences(Entry.DRAWER).edit().putBoolean(SHOWN, shown).apply();
    }

    void update(List<Category> categories) {
        // an empty folder is not shown
        if (!CategoryMappings.isMostUsedShown()) {
            setApplications(new ArrayList<>());

            return;
        }

        List<LauncherApplication> used = new ArrayList<>();

        // hidden and uninstalled apps are not in any category
        for (Category category : categories) {
            for (LauncherApplication application : category.getAll()) {
                ProfileApplicationManager manager = ProfileManager.getInstance()
                        .getProfile(application.getProfile());

                // a removed work profile leaves its apps behind
                if (manager != null && manager.isVisibleToUser(application) &&
                        CategoryMappings.getLaunchCount(application) > 0) {
                    used.add(application);
                }
            }
        }

        used.sort(CategoryMappings::compareByUsage);

        setApplications(used.subList(0, Math.min(used.size(), MAX_SIZE)));
    }

    @Override
    public boolean isVirtual() {
        return true;
    }

    @Override
    public boolean isReorderable() {
        return false;
    }
}
